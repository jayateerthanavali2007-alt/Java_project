package com.bharatair.dto;

import com.bharatair.entity.RouteEntity;
import com.fasterxml.jackson.annotation.JsonProperty;

public record RouteRecommendationResponse(
        @JsonProperty("route") RouteEntity route,
        @JsonProperty("travel_date") String travelDate,
        @JsonProperty("fare_context") FareContextDto fareContext,
        @JsonProperty("deal_check") DealCheckDto dealCheck,
        @JsonProperty("book_or_wait") BookOrWaitDto bookOrWait
) {
    public record FareContextDto(
            @JsonProperty("current_fare_inr") Double currentFareInr,
            @JsonProperty("recorded_min_inr") Integer recordedMinInr,
            @JsonProperty("recorded_median_inr") Double recordedMedianInr,
            @JsonProperty("recorded_mean_inr") Double recordedMeanInr,
            @JsonProperty("recorded_flights_on_date") int recordedFlightsOnDate,
            @JsonProperty("fare_source") String fareSource,
            @JsonProperty("fare_type_label") String fareTypeLabel,
            @JsonProperty("is_live_airline_quote") boolean isLiveAirlineQuote
    ) {
    }

    public record DealCheckDto(
            @JsonProperty("recommendation") String recommendation,
            @JsonProperty("current_fare_inr") Double currentFareInr,
            @JsonProperty("typical_fare_inr") Double typicalFareInr,
            @JsonProperty("percentage_difference") Double percentageDifference,
            @JsonProperty("comparison_period") String comparisonPeriod,
            @JsonProperty("comparison_scope") String comparisonScope,
            @JsonProperty("observation_days") int observationDays,
            @JsonProperty("observation_flights") long observationFlights,
            @JsonProperty("metric_used") String metricUsed
    ) {
    }

    public record BookOrWaitDto(
            @JsonProperty("recommendation") String recommendation,
            @JsonProperty("display_message") String displayMessage,
            @JsonProperty("current_fare_inr") Double currentFareInr,
            @JsonProperty("typical_fare_inr") Double typicalFareInr,
            @JsonProperty("historical_range") HistoricalRangeDto historicalRange,
            @JsonProperty("reason") String reason,
            @JsonProperty("confidence") String confidence,
            @JsonProperty("observation_days") Integer observationDays,
            @JsonProperty("observation_flights") Long observationFlights,
            @JsonProperty("disclaimer") String disclaimer
    ) {
    }

    public record HistoricalRangeDto(
            @JsonProperty("min_inr") int minInr,
            @JsonProperty("max_inr") int maxInr,
            @JsonProperty("q25_inr") double q25Inr,
            @JsonProperty("q75_inr") double q75Inr
    ) {
    }
}
