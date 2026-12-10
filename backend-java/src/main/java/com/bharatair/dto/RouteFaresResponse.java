package com.bharatair.dto;

import com.bharatair.entity.RouteEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record RouteFaresResponse(
        @JsonProperty("route") RouteEntity route,
        @JsonProperty("dates") List<DailyFareBundle> dates
) {
    public record DailyFareBundle(
            @JsonProperty("departure_date") LocalDate departureDate,
            @JsonProperty("stats") DailyStatsSnapshot stats,
            @JsonProperty("cheapest_flight") FlightHighlightDetail cheapestFlight,
            @JsonProperty("highest_flight") FlightHighlightDetail highestFlight
    ) {
    }

    public record DailyStatsSnapshot(
            @JsonProperty("flight_count") int flightCount,
            @JsonProperty("mean_inr") Double meanInr,
            @JsonProperty("median_inr") Double medianInr,
            @JsonProperty("mode_inr") Double modeInr,
            @JsonProperty("std_dev_inr") Double stdDevInr,
            @JsonProperty("variance_inr") Double varianceInr,
            @JsonProperty("iqr_inr") Double iqrInr,
            @JsonProperty("min_inr") Double minInr,
            @JsonProperty("max_inr") Double maxInr
    ) {
    }

    public record FlightHighlightDetail(
            @JsonProperty("airline") String airline,
            @JsonProperty("flight_number") String flightNumber,
            @JsonProperty("aircraft_model") String aircraftModel,
            @JsonProperty("from_airport") String fromAirport,
            @JsonProperty("to_airport") String toAirport,
            @JsonProperty("fare_inr") double fareInr,
            @JsonProperty("co2_kg") Double co2Kg,
            @JsonProperty("departure_time") LocalDateTime departureTime,
            @JsonProperty("arrival_time") LocalDateTime arrivalTime,
            @JsonProperty("duration_min") int durationMin
    ) {
    }
}
