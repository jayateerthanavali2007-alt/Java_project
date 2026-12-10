package com.bharatair.service;

import com.bharatair.dto.FareDtos.FareSearchItem;
import com.bharatair.dto.FareDtos.LatestFareItem;
import com.bharatair.dto.FareDtos.RouteComparisonItem;
import com.bharatair.dto.RouteFaresResponse;
import com.bharatair.dto.RouteFaresResponse.DailyFareBundle;
import com.bharatair.dto.RouteFaresResponse.DailyStatsSnapshot;
import com.bharatair.dto.RouteFaresResponse.FlightHighlightDetail;
import com.bharatair.entity.DailyFareStatEntity;
import com.bharatair.entity.FlightHighlightEntity;
import com.bharatair.entity.RouteEntity;
import com.bharatair.exception.ResourceNotFoundException;
import com.bharatair.repository.FareStatsRepository;
import com.bharatair.repository.FlightHighlightRepository;
import com.bharatair.repository.RouteRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Service handling route lookups, fare bundles, search filtering, and route comparisons.
 */
@Service
public class RouteFareService {

    private final RouteRepository routeRepository;
    private final FareStatsRepository fareStatsRepository;
    private final FlightHighlightRepository flightHighlightRepository;

    public RouteFareService(
            RouteRepository routeRepository,
            FareStatsRepository fareStatsRepository,
            FlightHighlightRepository flightHighlightRepository
    ) {
        this.routeRepository = routeRepository;
        this.fareStatsRepository = fareStatsRepository;
        this.flightHighlightRepository = flightHighlightRepository;
    }

    public List<RouteEntity> getAllRoutes() {
        return routeRepository.findAllOrdered();
    }

    public RouteFaresResponse getRouteFares(String routeCode) {
        RouteEntity route = routeRepository.findByRouteCode(routeCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("Route not found"));

        List<DailyFareStatEntity> dailyRows = fareStatsRepository.findByRouteIdOrdered(route.routeId());
        List<FlightHighlightEntity> highlightRows = flightHighlightRepository.findByRouteIdOrdered(route.routeId());

        Map<LocalDate, Map<String, FlightHighlightDetail>> highlightsByDate = new HashMap<>();
        for (FlightHighlightEntity h : highlightRows) {
            highlightsByDate
                    .computeIfAbsent(h.departureDate(), ignored -> new HashMap<>())
                    .put(h.highlightType(), new FlightHighlightDetail(
                            h.airline(),
                            h.flightNumber(),
                            h.aircraftModel(),
                            h.fromAirport(),
                            h.toAirport(),
                            h.fareInr(),
                            h.co2Kg(),
                            h.departureTime(),
                            h.arrivalTime(),
                            h.durationMin()
                    ));
        }

        List<DailyFareBundle> dates = new ArrayList<>(dailyRows.size());
        for (DailyFareStatEntity row : dailyRows) {
            Map<String, FlightHighlightDetail> dayHighlights = highlightsByDate.getOrDefault(row.departureDate(), Map.of());
            dates.add(new DailyFareBundle(
                    row.departureDate(),
                    new DailyStatsSnapshot(
                            row.flightCount(),
                            row.meanInr(),
                            row.medianInr(),
                            row.modeInr(),
                            row.stdDevInr(),
                            row.varianceInr(),
                            row.iqrInr(),
                            row.minInr(),
                            row.maxInr()
                    ),
                    dayHighlights.get("cheapest"),
                    dayHighlights.get("highest")
            ));
        }

        return new RouteFaresResponse(route, dates);
    }

    public Object getLatestFares() {
        Optional<LocalDate> latestDate = fareStatsRepository.findLatestDepartureDate();
        if (latestDate.isEmpty()) {
            return Map.of("message", "No fare data available");
        }
        List<LatestFareItem> items = fareStatsRepository.findLatestFaresByDate(latestDate.get());
        return items;
    }

    public List<FareSearchItem> searchFares(String origin, String destination, LocalDate departureDate) {
        return fareStatsRepository.searchFares(origin, destination, departureDate);
    }

    public List<RouteComparisonItem> getRouteComparison() {
        return fareStatsRepository.findRouteComparison();
    }
}
