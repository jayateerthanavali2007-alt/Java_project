package com.bharatair.dto;

import com.bharatair.entity.RouteEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record FlightAlternativesResponse(
        @JsonProperty("route") RouteEntity route,
        @JsonProperty("travel_date") String travelDate,
        @JsonProperty("reference_fare_inr") Integer referenceFareInr,
        @JsonProperty("reference_source") String referenceSource,
        @JsonProperty("reference_airline") String referenceAirline,
        @JsonProperty("data_type") String dataType,
        @JsonProperty("data_label") String dataLabel,
        @JsonProperty("message") String message,
        @JsonProperty("alternatives") List<FlightAlternativeItem> alternatives
) {
    public record FlightAlternativeItem(
            @JsonProperty("alternative_type") String alternativeType,
            @JsonProperty("airline") String airline,
            @JsonProperty("flight_number") String flightNumber,
            @JsonProperty("aircraft_model") String aircraftModel,
            @JsonProperty("travel_date") String travelDate,
            @JsonProperty("weekday") String weekday,
            @JsonProperty("days_from_selected") Long daysFromSelected,
            @JsonProperty("departure_time") String departureTime,
            @JsonProperty("arrival_time") String arrivalTime,
            @JsonProperty("duration_min") Integer durationMin,
            @JsonProperty("fare_inr") int fareInr,
            @JsonProperty("price_difference_inr") int priceDifferenceInr,
            @JsonProperty("potential_savings_inr") int potentialSavingsInr,
            @JsonProperty("potential_savings_pct") double potentialSavingsPct,
            @JsonProperty("data_status") String dataStatus
    ) {
    }
}
