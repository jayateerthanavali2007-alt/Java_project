package com.bharatair.service;

import com.bharatair.dto.AirfareIndexResponse;
import com.bharatair.dto.AirfareIndexResponse.AirfareIndexHistoryResponse;
import com.bharatair.dto.AirfareIndexResponse.FreshnessMetadata;
import com.bharatair.dto.AirfareIndexResponse.IndexHistoryPoint;
import com.bharatair.dto.AirfareIndexResponse.RouteBreakdownItem;
import com.bharatair.repository.FareStatsRepository;
import com.bharatair.repository.FareStatsRepository.BasketObservationRow;
import com.bharatair.repository.FareStatsRepository.FreshnessRow;
import com.bharatair.util.StatsMathUtil;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Service;

/**
 * Computes the 18-route weighted BharatAir Composite Index from Embedded H2 daily_fare_stats.
 * Direct Java port of compute_airfare_index in backend/analytics.py.
 */
@Service
public class AirfareIndexService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String FORMULA_BASE = "Index = 100 * sum(weight * (current_fare / base_fare))";
    private static final String FORMULA_NORMALIZED = "Index = 100 * sum(normalized_weight * (current_fare / base_fare))";

    public static final Map<String, Double> ROUTE_WEIGHTS;
    public static final double WEIGHT_SUM;

    static {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put("DEL-BOM", 0.12);
        weights.put("DEL-BLR", 0.10);
        weights.put("BOM-BLR", 0.08);
        weights.put("DEL-HYD", 0.07);
        weights.put("DEL-MAA", 0.07);
        weights.put("BOM-MAA", 0.06);
        weights.put("BOM-HYD", 0.06);
        weights.put("DEL-CCU", 0.06);
        weights.put("BLR-HYD", 0.05);
        weights.put("DEL-GOI", 0.05);
        weights.put("BOM-GOI", 0.05);
        weights.put("BLR-MAA", 0.04);
        weights.put("DEL-COK", 0.04);
        weights.put("BOM-CCU", 0.04);
        weights.put("DEL-AMD", 0.04);
        weights.put("BLR-COK", 0.03);
        weights.put("DEL-JAI", 0.03);
        weights.put("BOM-PNQ", 0.01);
        ROUTE_WEIGHTS = Collections.unmodifiableMap(weights);
        WEIGHT_SUM = StatsMathUtil.round(weights.values().stream().mapToDouble(Double::doubleValue).sum(), 6);
        if (Math.abs(WEIGHT_SUM - 1.0) > 1e-6) {
            throw new IllegalStateException("Basket route weights must sum to 1.0, got " + WEIGHT_SUM);
        }
    }

    private final FareStatsRepository fareStatsRepository;

    public AirfareIndexService(FareStatsRepository fareStatsRepository) {
        this.fareStatsRepository = fareStatsRepository;
    }

    public AirfareIndexResponse computeAirfareIndex() {
        FreshnessRow freshnessRow = fareStatsRepository.findFreshnessSummary();
        List<BasketObservationRow> rawRows = fareStatsRepository.findBasketObservations(ROUTE_WEIGHTS.keySet());

        ZonedDateTime nowIst = ZonedDateTime.now(IST);
        LocalDate todayIst = nowIst.toLocalDate();
        LocalDate earliestDbDate = freshnessRow != null ? freshnessRow.earliestDate() : null;
        LocalDate latestDbDate = freshnessRow != null ? freshnessRow.latestDate() : null;
        Long horizonDays = latestDbDate != null ? ChronoUnit.DAYS.between(todayIst, latestDbDate) : null;

        String freshnessStatus;
        if (horizonDays == null) {
            freshnessStatus = "unknown";
        } else if (horizonDays >= 0) {
            freshnessStatus = "up_to_date";
        } else {
            freshnessStatus = "stale_by_" + (-horizonDays) + "_days";
        }

        FreshnessMetadata freshness = new FreshnessMetadata(
                nowIst.toOffsetDateTime().toString(),
                earliestDbDate != null ? earliestDbDate.toString() : null,
                latestDbDate != null ? latestDbDate.toString() : null,
                horizonDays,
                freshnessStatus,
                freshnessRow != null ? freshnessRow.totalRoutes() : 0,
                freshnessRow != null ? freshnessRow.totalDailyRecords() : 0,
                freshnessRow != null ? freshnessRow.totalFlightsObserved() : 0L,
                "Embedded Java H2 (daily_fare_stats)"
        );

        if (rawRows.isEmpty()) {
            return new AirfareIndexResponse(
                    "no_data",
                    FORMULA_BASE,
                    null,
                    null,
                    WEIGHT_SUM,
                    0.0,
                    freshness,
                    null,
                    List.of(),
                    List.of()
            );
        }

        List<BasketObservationRow> valid = rawRows.stream()
                .filter(r -> r.flightCount() > 0 && r.meanInr() != null && r.meanInr() > 0 && ROUTE_WEIGHTS.containsKey(r.routeCode()))
                .toList();

        if (valid.isEmpty()) {
            return new AirfareIndexResponse(
                    "no_valid_fares",
                    FORMULA_BASE,
                    null,
                    null,
                    WEIGHT_SUM,
                    0.0,
                    freshness,
                    null,
                    List.of(),
                    List.of()
            );
        }

        LocalDate baseDate = valid.stream()
                .map(BasketObservationRow::departureDate)
                .min(LocalDate::compareTo)
                .orElseThrow();

        Map<String, Double> baseDayFares = new HashMap<>();
        Map<String, Double> earliestRouteFares = new HashMap<>();
        for (BasketObservationRow row : valid) {
            if (row.departureDate().equals(baseDate)) {
                baseDayFares.put(row.routeCode(), row.meanInr());
            }
            earliestRouteFares.putIfAbsent(row.routeCode(), row.meanInr());
        }

        Map<String, Double> baseFares = new HashMap<>();
        for (String code : ROUTE_WEIGHTS.keySet()) {
            Double bf = baseDayFares.getOrDefault(code, earliestRouteFares.get(code));
            if (bf != null && Double.isFinite(bf) && bf > 0) {
                baseFares.put(code, bf);
            }
        }

        Map<LocalDate, List<BasketObservationRow>> byDate = new TreeMap<>();
        for (BasketObservationRow row : valid) {
            if (baseFares.containsKey(row.routeCode())) {
                byDate.computeIfAbsent(row.departureDate(), ignored -> new ArrayList<>()).add(row);
            }
        }

        List<LocalDate> sortedDates = new ArrayList<>(byDate.keySet());
        List<IndexHistoryPoint> history = new ArrayList<>();
        List<RouteBreakdownItem> latestBreakdown = new ArrayList<>();

        for (int i = 0; i < sortedDates.size(); i++) {
            LocalDate dt = sortedDates.get(i);
            List<BasketObservationRow> dayRows = byDate.get(dt);
            double activeWeightSum = dayRows.stream()
                    .mapToDouble(r -> ROUTE_WEIGHTS.getOrDefault(r.routeCode(), 0.0))
                    .sum();
            if (activeWeightSum <= 0) {
                continue;
            }

            double contributionSum = 0.0;
            double weightedFareSum = 0.0;
            long flightsSampled = 0;
            Set<String> presentCodes = new HashSet<>();
            List<RouteBreakdownItem> dayBreakdown = new ArrayList<>();

            for (BasketObservationRow row : dayRows) {
                presentCodes.add(row.routeCode());
                double weight = ROUTE_WEIGHTS.get(row.routeCode());
                double normalizedWeight = weight / activeWeightSum;
                double baseFare = baseFares.get(row.routeCode());
                double priceRelative = row.meanInr() / baseFare;
                double contribution = 100.0 * normalizedWeight * priceRelative;

                contributionSum += contribution;
                weightedFareSum += normalizedWeight * row.meanInr();
                flightsSampled += row.flightCount();

                if (i == sortedDates.size() - 1) {
                    dayBreakdown.add(new RouteBreakdownItem(
                            row.routeCode(),
                            StatsMathUtil.round4(weight),
                            StatsMathUtil.round4(normalizedWeight),
                            StatsMathUtil.round2(baseFare),
                            StatsMathUtil.round2(row.meanInr()),
                            StatsMathUtil.round4(priceRelative),
                            StatsMathUtil.round2(contribution)
                    ));
                }
            }

            List<String> missing = ROUTE_WEIGHTS.keySet().stream()
                    .filter(code -> !presentCodes.contains(code))
                    .sorted()
                    .toList();

            history.add(new IndexHistoryPoint(
                    dt.toString(),
                    StatsMathUtil.round2(contributionSum),
                    StatsMathUtil.round2(weightedFareSum),
                    dayRows.size(),
                    ROUTE_WEIGHTS.size(),
                    StatsMathUtil.round4(activeWeightSum),
                    missing,
                    flightsSampled
            ));

            if (i == sortedDates.size() - 1) {
                dayBreakdown.sort(Comparator.comparingDouble(RouteBreakdownItem::configuredWeight).reversed());
                latestBreakdown = dayBreakdown;
            }
        }

        IndexHistoryPoint latestEntry = history.isEmpty() ? null : history.get(history.size() - 1);
        IndexHistoryPoint prevEntry = history.size() >= 2 ? history.get(history.size() - 2) : null;
        double dailyChange = (latestEntry != null && prevEntry != null)
                ? StatsMathUtil.round2(latestEntry.indexValue() - prevEntry.indexValue())
                : 0.0;

        return new AirfareIndexResponse(
                "ok",
                FORMULA_NORMALIZED,
                "daily_fare_stats.mean_inr (direct Economy flights, flight_count > 0)",
                baseDate.toString(),
                WEIGHT_SUM,
                dailyChange,
                freshness,
                latestEntry,
                history,
                latestBreakdown
        );
    }

    public AirfareIndexHistoryResponse computeAirfareIndexHistory() {
        AirfareIndexResponse full = computeAirfareIndex();
        return new AirfareIndexHistoryResponse(
                full.status(),
                full.formula(),
                full.baseDate(),
                full.dataFreshness(),
                full.history()
        );
    }
}
