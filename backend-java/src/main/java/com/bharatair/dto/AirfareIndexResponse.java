package com.bharatair.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record AirfareIndexResponse(
        @JsonProperty("status") String status,
        @JsonProperty("formula") String formula,
        @JsonProperty("fare_observation_metric") String fareObservationMetric,
        @JsonProperty("base_date") String baseDate,
        @JsonProperty("configured_weight_sum") double configuredWeightSum,
        @JsonProperty("daily_change") double dailyChange,
        @JsonProperty("data_freshness") FreshnessMetadata dataFreshness,
        @JsonProperty("latest") IndexHistoryPoint latest,
        @JsonProperty("history") List<IndexHistoryPoint> history,
        @JsonProperty("route_breakdown") List<RouteBreakdownItem> routeBreakdown
) {
    public record FreshnessMetadata(
            @JsonProperty("calculation_date") String calculationDate,
            @JsonProperty("earliest_departure_date") String earliestDepartureDate,
            @JsonProperty("latest_departure_date") String latestDepartureDate,
            @JsonProperty("forward_horizon_days") Long forwardHorizonDays,
            @JsonProperty("freshness_status") String freshnessStatus,
            @JsonProperty("total_routes_in_db") int totalRoutesInDb,
            @JsonProperty("total_daily_records_in_db") int totalDailyRecordsInDb,
            @JsonProperty("total_flights_observed") long totalFlightsObserved,
            @JsonProperty("source") String source
    ) {
    }

    public record IndexHistoryPoint(
            @JsonProperty("date") String date,
            @JsonProperty("index_value") double indexValue,
            @JsonProperty("weighted_avg_fare_inr") double weightedAvgFareInr,
            @JsonProperty("active_routes") int activeRoutes,
            @JsonProperty("total_basket_routes") int totalBasketRoutes,
            @JsonProperty("coverage_weight") double coverageWeight,
            @JsonProperty("missing_routes") List<String> missingRoutes,
            @JsonProperty("flights_sampled") long flightsSampled
    ) {
    }

    public record RouteBreakdownItem(
            @JsonProperty("route_code") String routeCode,
            @JsonProperty("configured_weight") double configuredWeight,
            @JsonProperty("normalized_weight") double normalizedWeight,
            @JsonProperty("base_fare_inr") double baseFareInr,
            @JsonProperty("current_fare_inr") double currentFareInr,
            @JsonProperty("price_relative") double priceRelative,
            @JsonProperty("index_contribution") double indexContribution
    ) {
    }

    public record AirfareIndexHistoryResponse(
            @JsonProperty("status") String status,
            @JsonProperty("formula") String formula,
            @JsonProperty("base_date") String baseDate,
            @JsonProperty("data_freshness") FreshnessMetadata dataFreshness,
            @JsonProperty("history") List<IndexHistoryPoint> history
    ) {
    }
}
