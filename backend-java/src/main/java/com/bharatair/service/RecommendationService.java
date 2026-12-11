package com.bharatair.service;

import com.bharatair.dto.CheapestDatesResponse;
import com.bharatair.dto.CheapestDatesResponse.CalendarDateCell;
import com.bharatair.dto.CheapestDatesResponse.CheapestDateDetail;
import com.bharatair.dto.CheapestDatesResponse.DateRangeDto;
import com.bharatair.dto.CheapestDatesResponse.LowPriceDateDto;
import com.bharatair.dto.FlightAlternativesResponse;
import com.bharatair.dto.FlightAlternativesResponse.FlightAlternativeItem;
import com.bharatair.dto.RouteRecommendationResponse;
import com.bharatair.dto.RouteRecommendationResponse.BookOrWaitDto;
import com.bharatair.dto.RouteRecommendationResponse.DealCheckDto;
import com.bharatair.dto.RouteRecommendationResponse.FareContextDto;
import com.bharatair.dto.RouteRecommendationResponse.HistoricalRangeDto;
import com.bharatair.entity.DailyFareStatEntity;
import com.bharatair.entity.FlightHighlightEntity;
import com.bharatair.entity.RouteEntity;
import com.bharatair.exception.ResourceNotFoundException;
import com.bharatair.repository.FareStatsRepository;
import com.bharatair.repository.FareStatsRepository.CheapestDateRow;
import com.bharatair.repository.FlightHighlightRepository;
import com.bharatair.repository.RouteRepository;
import com.bharatair.util.StatsMathUtil;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Computes route deal recommendations, cheapest travel dates, and flight alternatives.
 * Direct Java port of compute_route_recommendations, compute_cheapest_dates, and
 * compute_flight_alternatives in backend/analytics.py.
 */
@Service
public class RecommendationService {

    private static final DateTimeFormatter MIN_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final String HISTORICAL_DISCLAIMER =
            "Based on historical H2 database records only; future airfare movements are not guaranteed.";

    private final RouteRepository routeRepository;
    private final FareStatsRepository fareStatsRepository;
    private final FlightHighlightRepository flightHighlightRepository;

    public RecommendationService(
            RouteRepository routeRepository,
            FareStatsRepository fareStatsRepository,
            FlightHighlightRepository flightHighlightRepository
    ) {
        this.routeRepository = routeRepository;
        this.fareStatsRepository = fareStatsRepository;
        this.flightHighlightRepository = flightHighlightRepository;
    }

    public RouteRecommendationResponse computeRecommendations(
            String routeCode,
            LocalDate travelDate,
            Integer currentFare
    ) {
        String code = routeCode.trim().toUpperCase(Locale.ROOT);
        RouteEntity route = routeRepository.findByRouteCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found"));

        List<DailyFareStatEntity> rows = fareStatsRepository.findByRouteIdOrdered(route.routeId());
        if (rows.isEmpty()) {
            return new RouteRecommendationResponse(
                    route,
                    travelDate != null ? travelDate.toString() : null,
                    new FareContextDto(
                            currentFare != null ? currentFare.doubleValue() : null,
                            null,
                            null,
                            null,
                            0,
                            currentFare != null ? "user_input" : "unavailable",
                            currentFare != null ? "User-entered live quote" : "No fare available in database",
                            currentFare != null
                    ),
                    new DealCheckDto(
                            "Not Enough Data",
                            currentFare != null ? currentFare.doubleValue() : null,
                            null,
                            null,
                            "No historical records available for this route",
                            "Same route",
                            0,
                            0L,
                            null
                    ),
                    new BookOrWaitDto(
                            "Price Uncertain",
                            "Not enough data to recommend.",
                            currentFare != null ? currentFare.doubleValue() : null,
                            null,
                            null,
                            "Not enough data to recommend. No historical fare records exist for this route.",
                            "Low",
                            null,
                            null,
                            "Historical estimates only; future prices are not guaranteed."
                    )
            );
        }

        List<DailyFareStatEntity> valid = rows.stream()
                .filter(r -> r.flightCount() > 0 && (isPositive(r.minInr()) || isPositive(r.medianInr())))
                .toList();

        LocalDate targetDate = travelDate;
        if (targetDate == null) {
            targetDate = !valid.isEmpty() ? valid.get(0).departureDate() : rows.get(0).departureDate();
        }

        LocalDate resolvedTargetDate = targetDate;
        Optional<DailyFareStatEntity> targetRowOpt = rows.stream()
                .filter(r -> r.departureDate().equals(resolvedTargetDate))
                .findFirst();

        Integer recordedMin = null;
        Double recordedMedian = null;
        Double recordedMean = null;
        int recordedFlights = 0;

        if (targetRowOpt.isPresent()) {
            DailyFareStatEntity targetRow = targetRowOpt.get();
            recordedFlights = targetRow.flightCount();
            if (isPositive(targetRow.minInr())) {
                recordedMin = (int) Math.round(targetRow.minInr());
            }
            if (isPositive(targetRow.medianInr())) {
                recordedMedian = StatsMathUtil.round2(targetRow.medianInr());
            }
            if (isPositive(targetRow.meanInr())) {
                recordedMean = StatsMathUtil.round2(targetRow.meanInr());
            }
        }

        Double activeFare;
        String fareSource;
        String fareLabel;
        boolean isLiveQuote;
        boolean useMedianBaseline;

        if (currentFare != null) {
            activeFare = currentFare.doubleValue();
            fareSource = "user_input";
            fareLabel = "User-entered fare quote (compared against historical typical median fares)";
            isLiveQuote = true;
            useMedianBaseline = true;
        } else if (recordedMin != null) {
            activeFare = recordedMin.doubleValue();
            fareSource = "database_recorded_snapshot";
            fareLabel = "Recorded lowest Economy fare for " + resolvedTargetDate + " (historical dataset, not a live airline quote)";
            isLiveQuote = false;
            useMedianBaseline = false;
        } else if (recordedMedian != null) {
            activeFare = recordedMedian;
            fareSource = "database_recorded_snapshot";
            fareLabel = "Recorded median Economy fare for " + resolvedTargetDate + " (historical dataset, not a live airline quote)";
            isLiveQuote = false;
            useMedianBaseline = true;
        } else {
            activeFare = null;
            fareSource = "unavailable";
            fareLabel = "No direct flights recorded on " + resolvedTargetDate + " for " + code;
            isLiveQuote = false;
            useMedianBaseline = false;
        }

        List<DailyFareStatEntity> cohortAll = valid.stream()
                .filter(r -> !r.departureDate().equals(resolvedTargetDate))
                .toList();
        if (cohortAll.size() < 4) {
            cohortAll = valid;
        }

        boolean targetIsWeekend = isWeekend(resolvedTargetDate);
        List<DailyFareStatEntity> cohortSimilar = cohortAll.stream()
                .filter(r -> isWeekend(r.departureDate()) == targetIsWeekend)
                .toList();
        long similarFlights = cohortSimilar.stream().mapToLong(DailyFareStatEntity::flightCount).sum();

        List<DailyFareStatEntity> cohort;
        String scopeLabel;
        if (cohortSimilar.size() >= 4 && similarFlights >= 10) {
            cohort = cohortSimilar;
            String dayKind = targetIsWeekend ? "Fri-Sun" : "Mon-Thu";
            scopeLabel = "Same route (" + code + ") · Similar travel days (" + dayKind + ")";
        } else {
            cohort = cohortAll;
            scopeLabel = "Same route (" + code + ") · All recorded travel dates";
        }

        List<Double> series = new ArrayList<>();
        long obsFlights = 0;
        for (DailyFareStatEntity item : cohort) {
            Double val = useMedianBaseline ? item.medianInr() : item.minInr();
            if (isPositive(val)) {
                series.add(val);
                obsFlights += item.flightCount();
            }
        }
        int obsDays = series.size();
        String metricCol = useMedianBaseline ? "median_inr" : "min_inr";

        FareContextDto fareContext = new FareContextDto(
                activeFare != null ? StatsMathUtil.round2(activeFare) : null,
                recordedMin,
                recordedMedian,
                recordedMean,
                recordedFlights,
                fareSource,
                fareLabel,
                isLiveQuote
        );

        if (activeFare == null || obsDays < 4 || obsFlights < 10) {
            String minDate = !valid.isEmpty() ? valid.get(0).departureDate().toString() : null;
            String maxDate = !valid.isEmpty() ? valid.get(valid.size() - 1).departureDate().toString() : null;
            String periodStr = (minDate != null && maxDate != null) ? minDate + " to " + maxDate : "No valid dates";
            Double typicalVal = obsDays > 0 ? StatsMathUtil.round2(StatsMathUtil.median(series)) : null;

            return new RouteRecommendationResponse(
                    route,
                    resolvedTargetDate.toString(),
                    fareContext,
                    new DealCheckDto(
                            "Not Enough Data",
                            fareContext.currentFareInr(),
                            typicalVal,
                            null,
                            periodStr + " (" + obsDays + " valid days)",
                            scopeLabel,
                            obsDays,
                            obsFlights,
                            metricCol
                    ),
                    new BookOrWaitDto(
                            "Price Uncertain",
                            "Not enough data to recommend.",
                            fareContext.currentFareInr(),
                            typicalVal,
                            null,
                            "Not enough data to recommend. Found " + obsDays + " valid comparison days ("
                                    + obsFlights + " flights) and " + (activeFare != null ? "a fare" : "no fare")
                                    + " for " + resolvedTargetDate + ".",
                            "Low",
                            null,
                            null,
                            "Historical estimates only; future prices are not guaranteed."
                    )
            );
        }

        double typicalFare = StatsMathUtil.median(series);
        double pctDiff = StatsMathUtil.round1(((activeFare - typicalFare) / typicalFare) * 100.0);

        String dealRec;
        if (pctDiff <= -10.0) {
            dealRec = "Great Deal";
        } else if (pctDiff <= 10.0) {
            dealRec = "Fair Price";
        } else {
            dealRec = "Expensive";
        }

        LocalDate periodStart = cohort.stream().map(DailyFareStatEntity::departureDate).min(LocalDate::compareTo).orElseThrow();
        LocalDate periodEnd = cohort.stream().map(DailyFareStatEntity::departureDate).max(LocalDate::compareTo).orElseThrow();

        List<Double> windowSeries = new ArrayList<>();
        long validWindowFlights = 0;
        for (DailyFareStatEntity item : valid) {
            Double val = useMedianBaseline ? item.medianInr() : item.minInr();
            if (isPositive(val)) {
                windowSeries.add(val);
                validWindowFlights += item.flightCount();
            }
        }
        int validWindowDays = windowSeries.size();

        int histMin = (int) Math.round(StatsMathUtil.min(windowSeries));
        int histMax = (int) Math.round(StatsMathUtil.max(windowSeries));
        double q25 = StatsMathUtil.percentileLinear(windowSeries, 25.0);
        double q75 = StatsMathUtil.percentileLinear(windowSeries, 75.0);
        double stdVal = StatsMathUtil.sampleStdDev(windowSeries);
        double meanVal = StatsMathUtil.mean(windowSeries);
        double cv = meanVal > 0 ? stdVal / meanVal : 0.0;

        String confidence;
        if (validWindowDays >= 8 && validWindowFlights >= 100 && cv <= 0.35) {
            confidence = "High";
        } else if (validWindowDays >= 5 && validWindowFlights >= 30) {
            confidence = "Medium";
        } else {
            confidence = "Low";
        }

        String bookRec;
        String reason;
        String activeStr = StatsMathUtil.formatCommaInt(activeFare);
        String typicalStr = StatsMathUtil.formatCommaInt(typicalFare);
        String histMinStr = StatsMathUtil.formatCommaInt(histMin);
        String histMaxStr = StatsMathUtil.formatCommaInt(histMax);

        if (pctDiff <= -10.0 || activeFare <= q25) {
            bookRec = "Book Now";
            reason = String.format(
                    Locale.US,
                    "Current fare (₹%s) is %.1f%% %s the typical fare (₹%s) and sits in the lower quartile of the ₹%s–₹%s historical range.",
                    activeStr,
                    Math.abs(pctDiff),
                    pctDiff <= 0 ? "below" : "above",
                    typicalStr,
                    histMinStr,
                    histMaxStr
            );
        } else if (pctDiff >= 10.0 && activeFare >= q75) {
            bookRec = "Wait";
            reason = String.format(
                    Locale.US,
                    "Current fare (₹%s) is %.1f%% above the typical fare (₹%s) and near the upper end of the ₹%s–₹%s historical range; lower fares appeared on other dates in this route window.",
                    activeStr,
                    pctDiff,
                    typicalStr,
                    histMinStr,
                    histMaxStr
            );
        } else {
            bookRec = "Price Uncertain";
            reason = String.format(
                    Locale.US,
                    "Current fare (₹%s) is %.1f%% %s the typical fare (₹%s) within a ₹%s–₹%s observed range, showing no strong directional signal.",
                    activeStr,
                    Math.abs(pctDiff),
                    pctDiff < 0 ? "below" : "above",
                    typicalStr,
                    histMinStr,
                    histMaxStr
            );
        }

        String metricUsedLabel = useMedianBaseline
                ? "historical median of daily median fares"
                : "historical median of daily lowest fares";

        return new RouteRecommendationResponse(
                route,
                resolvedTargetDate.toString(),
                fareContext,
                new DealCheckDto(
                        dealRec,
                        StatsMathUtil.round2(activeFare),
                        StatsMathUtil.round2(typicalFare),
                        pctDiff,
                        periodStart + " to " + periodEnd,
                        scopeLabel,
                        obsDays,
                        obsFlights,
                        metricUsedLabel
                ),
                new BookOrWaitDto(
                        bookRec,
                        bookRec,
                        StatsMathUtil.round2(activeFare),
                        StatsMathUtil.round2(typicalFare),
                        new HistoricalRangeDto(
                                histMin,
                                histMax,
                                StatsMathUtil.round2(q25),
                                StatsMathUtil.round2(q75)
                        ),
                        reason,
                        confidence,
                        validWindowDays,
                        validWindowFlights,
                        HISTORICAL_DISCLAIMER
                )
        );
    }

    public CheapestDatesResponse computeCheapestDates(
            String routeCode,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate selectedDate
    ) {
        String code = routeCode.trim().toUpperCase(Locale.ROOT);
        RouteEntity route = routeRepository.findByRouteCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found"));

        List<CheapestDateRow> rows = fareStatsRepository.findCheapestDateRows(route.routeId());
        if (rows.isEmpty()) {
            return new CheapestDatesResponse(
                    route,
                    "historical_estimate",
                    "Historical fare estimates from Embedded Java H2 (not currently bookable live fares).",
                    null,
                    null,
                    selectedDate != null ? selectedDate.toString() : null,
                    null,
                    null,
                    List.of(),
                    null,
                    null,
                    List.of()
            );
        }

        LocalDate minAvail = rows.stream().map(CheapestDateRow::departureDate).min(LocalDate::compareTo).orElseThrow();
        LocalDate maxAvail = rows.stream().map(CheapestDateRow::departureDate).max(LocalDate::compareTo).orElseThrow();

        LocalDate effStart = startDate != null ? startDate : minAvail;
        LocalDate effEnd = endDate != null ? endDate : maxAvail;
        if (effStart.isAfter(effEnd)) {
            LocalDate tmp = effStart;
            effStart = effEnd;
            effEnd = tmp;
        }

        LocalDate finalStart = effStart;
        LocalDate finalEnd = effEnd;
        List<CheapestDateRow> inRange = rows.stream()
                .filter(r -> !r.departureDate().isBefore(finalStart) && !r.departureDate().isAfter(finalEnd))
                .toList();

        List<CheapestDateRow> validRows = inRange.stream()
                .filter(RecommendationService::hasValidFare)
                .toList();

        CheapestDateRow cheapestRow = validRows.stream()
                .min(Comparator.comparingInt(RecommendationService::rowFare)
                        .thenComparing(CheapestDateRow::departureDate))
                .orElse(null);
        Integer cheapestFare = cheapestRow != null ? rowFare(cheapestRow) : null;

        LocalDate targetDate = selectedDate != null
                ? selectedDate
                : (!validRows.isEmpty() ? validRows.get(0).departureDate() : effStart);

        LocalDate resolvedTargetDate = targetDate;
        CheapestDateRow selectedRow = rows.stream()
                .filter(r -> r.departureDate().equals(resolvedTargetDate))
                .findFirst()
                .orElse(null);
        Integer selectedFare = (selectedRow != null && hasValidFare(selectedRow)) ? rowFare(selectedRow) : null;

        Integer savingsInr = null;
        Double savingsPct = null;
        if (selectedFare != null && cheapestFare != null) {
            savingsInr = Math.max(0, selectedFare - cheapestFare);
            savingsPct = selectedFare > 0 ? StatsMathUtil.round1((savingsInr / (double) selectedFare) * 100.0) : 0.0;
        }

        List<CheapestDateRow> sortedLow = validRows.stream()
                .sorted(Comparator.comparingInt(RecommendationService::rowFare)
                        .thenComparing(CheapestDateRow::departureDate))
                .toList();

        Set<LocalDate> lowDateSet = new HashSet<>();
        for (int i = 0; i < Math.min(3, sortedLow.size()); i++) {
            lowDateSet.add(sortedLow.get(i).departureDate());
        }

        List<LowPriceDateDto> otherLowDates = new ArrayList<>();
        for (CheapestDateRow r : sortedLow) {
            if (cheapestRow != null && r.departureDate().equals(cheapestRow.departureDate())) {
                continue;
            }
            int fareVal = rowFare(r);
            otherLowDates.add(new LowPriceDateDto(
                    r.departureDate().toString(),
                    weekdayShort(r.departureDate()),
                    fareVal,
                    isPositive(r.meanInr()) ? StatsMathUtil.round2(r.meanInr()) : null,
                    r.flightCount(),
                    r.cheapestAirline(),
                    selectedFare != null ? Math.max(0, selectedFare - fareVal) : null
            ));
            if (otherLowDates.size() >= 4) {
                break;
            }
        }

        List<CalendarDateCell> calendarDates = new ArrayList<>();
        for (CheapestDateRow r : inRange) {
            boolean hasFlights = hasValidFare(r);
            Integer fareVal = hasFlights ? rowFare(r) : null;
            calendarDates.add(new CalendarDateCell(
                    r.departureDate().toString(),
                    weekdayShort(r.departureDate()),
                    r.flightCount(),
                    fareVal,
                    hasFlights && isPositive(r.meanInr()) ? StatsMathUtil.round2(r.meanInr()) : null,
                    hasFlights ? r.cheapestAirline() : null,
                    cheapestRow != null && r.departureDate().equals(cheapestRow.departureDate()),
                    r.departureDate().equals(resolvedTargetDate),
                    lowDateSet.contains(r.departureDate()),
                    (selectedFare != null && fareVal != null) ? Math.max(0, selectedFare - fareVal) : null
            ));
        }

        CheapestDateDetail cheapestDetail = cheapestRow == null ? null : new CheapestDateDetail(
                cheapestRow.departureDate().toString(),
                weekdayShort(cheapestRow.departureDate()),
                cheapestFare,
                isPositive(cheapestRow.meanInr()) ? StatsMathUtil.round2(cheapestRow.meanInr()) : null,
                cheapestRow.flightCount(),
                cheapestRow.cheapestAirline(),
                cheapestRow.cheapestFlightNumber()
        );

        return new CheapestDatesResponse(
                route,
                "historical_estimate",
                "Historical fare estimates from Embedded Java H2 (not currently bookable live fares).",
                new DateRangeDto(minAvail.toString(), maxAvail.toString()),
                new DateRangeDto(effStart.toString(), effEnd.toString()),
                resolvedTargetDate.toString(),
                selectedFare,
                cheapestDetail,
                otherLowDates,
                savingsInr,
                savingsPct,
                calendarDates
        );
    }

    public FlightAlternativesResponse computeFlightAlternatives(
            String routeCode,
            LocalDate travelDate,
            Integer currentFare
    ) {
        return computeFlightAlternatives(routeCode, travelDate, currentFare, 8);
    }

    public FlightAlternativesResponse computeFlightAlternatives(
            String routeCode,
            LocalDate travelDate,
            Integer currentFare,
            int maxResults
    ) {
        String code = routeCode.trim().toUpperCase(Locale.ROOT);
        RouteEntity route = routeRepository.findByRouteCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found"));

        List<DailyFareStatEntity> dailyRows = fareStatsRepository.findByRouteIdOrdered(route.routeId());
        List<FlightHighlightEntity> highlightRows = flightHighlightRepository.findByRouteIdOrderedByFare(route.routeId());

        List<DailyFareStatEntity> validDaily = dailyRows.stream()
                .filter(r -> r.flightCount() > 0 && (isPositive(r.minInr()) || isPositive(r.meanInr())))
                .toList();

        LocalDate targetDate = travelDate != null
                ? travelDate
                : (!validDaily.isEmpty() ? validDaily.get(0).departureDate() : null);

        LocalDate resolvedTargetDate = targetDate;
        DailyFareStatEntity targetDaily = resolvedTargetDate == null ? null : validDaily.stream()
                .filter(r -> r.departureDate().equals(resolvedTargetDate))
                .findFirst()
                .orElse(null);

        FlightHighlightEntity targetCheapestHl = resolvedTargetDate == null ? null : highlightRows.stream()
                .filter(h -> h.departureDate().equals(resolvedTargetDate) && "cheapest".equalsIgnoreCase(h.highlightType()))
                .findFirst()
                .orElse(null);

        Integer referenceFare;
        String referenceSource;
        if (currentFare != null) {
            referenceFare = currentFare;
            referenceSource = "user_input";
        } else if (targetDaily != null) {
            double raw = isPositive(targetDaily.minInr()) ? targetDaily.minInr() : targetDaily.meanInr();
            referenceFare = (int) Math.round(raw);
            referenceSource = "database_recorded_snapshot";
        } else {
            referenceFare = null;
            referenceSource = "unavailable";
        }

        if (referenceFare == null) {
            return new FlightAlternativesResponse(
                    route,
                    resolvedTargetDate != null ? resolvedTargetDate.toString() : null,
                    null,
                    referenceSource,
                    null,
                    "historical_estimate",
                    "Historical fare observations from Embedded Java H2 (not live bookable flights).",
                    "No reference fare available for the selected date to compare alternatives.",
                    List.of()
            );
        }

        String targetAirline = targetCheapestHl != null ? targetCheapestHl.airline() : null;
        List<FlightAlternativeItem> alternatives = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();

        for (FlightHighlightEntity h : highlightRows) {
            int fareVal = (int) Math.round(h.fareInr());
            if (fareVal >= referenceFare) {
                continue;
            }

            LocalDate depDt = h.departureDate();
            boolean sameDate = resolvedTargetDate != null && depDt.equals(resolvedTargetDate);
            Long diffDays = resolvedTargetDate != null ? ChronoUnit.DAYS.between(resolvedTargetDate, depDt) : null;

            String altType;
            if (sameDate) {
                altType = "Same-date cheaper fare observation";
            } else if (targetAirline != null && !targetAirline.equals(h.airline())) {
                altType = "Different airline · Nearby date";
            } else {
                altType = "Nearby travel date";
            }

            String dedupKey = depDt + "|" + h.airline() + "|" + h.flightNumber() + "|" + fareVal;
            if (!seenKeys.add(dedupKey)) {
                continue;
            }

            int savings = referenceFare - fareVal;
            alternatives.add(new FlightAlternativeItem(
                    altType,
                    h.airline(),
                    h.flightNumber(),
                    h.aircraftModel(),
                    depDt.toString(),
                    weekdayShort(depDt),
                    diffDays,
                    h.departureTime() != null ? h.departureTime().format(MIN_TIME_FMT) : null,
                    h.arrivalTime() != null ? h.arrivalTime().format(MIN_TIME_FMT) : null,
                    h.durationMin(),
                    fareVal,
                    -savings,
                    savings,
                    StatsMathUtil.round1((savings / (double) referenceFare) * 100.0),
                    "Historical observation (not live bookable inventory)"
            ));
        }

        alternatives.sort(Comparator
                .comparingInt(FlightAlternativeItem::fareInr)
                .thenComparingLong(item -> item.daysFromSelected() != null ? Math.abs(item.daysFromSelected()) : 999L));

        if (alternatives.size() > maxResults) {
            alternatives = new ArrayList<>(alternatives.subList(0, maxResults));
        }

        String message = !alternatives.isEmpty()
                ? String.format(
                        Locale.US,
                        "Found %d cheaper historical observation(s) on %s below ₹%s.",
                        alternatives.size(),
                        code,
                        StatsMathUtil.formatCommaInt(referenceFare)
                )
                : String.format(
                        Locale.US,
                        "₹%s is already at or below all recorded historical fares for %s in the database.",
                        StatsMathUtil.formatCommaInt(referenceFare),
                        code
                );

        return new FlightAlternativesResponse(
                route,
                resolvedTargetDate != null ? resolvedTargetDate.toString() : null,
                referenceFare,
                referenceSource,
                targetAirline,
                "historical_estimate",
                "Historical fare observations from Embedded Java H2 (not live bookable flights).",
                message,
                alternatives
        );
    }

    private static boolean isPositive(Double val) {
        return val != null && val > 0.0;
    }

    private static boolean isWeekend(LocalDate date) {
        return date.getDayOfWeek().getValue() >= 5;
    }

    private static boolean hasValidFare(CheapestDateRow row) {
        return row.flightCount() > 0 && (isPositive(row.minInr()) || isPositive(row.meanInr()));
    }

    private static int rowFare(CheapestDateRow row) {
        double raw = isPositive(row.minInr()) ? row.minInr() : row.meanInr();
        return (int) Math.round(raw);
    }

    private static String weekdayShort(LocalDate date) {
        return date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
    }
}
