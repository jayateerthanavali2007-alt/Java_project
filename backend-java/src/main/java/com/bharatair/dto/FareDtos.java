package com.bharatair.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;

public final class FareDtos {

    private FareDtos() {
    }

    public record LatestFareItem(
            @JsonProperty("route_code") String routeCode,
            @JsonProperty("origin_code") String originCode,
            @JsonProperty("destination_code") String destinationCode,
            @JsonProperty("departure_date") LocalDate departureDate,
            @JsonProperty("flight_count") int flightCount,
            @JsonProperty("mean_inr") Double meanInr,
            @JsonProperty("median_inr") Double medianInr,
            @JsonProperty("mode_inr") Double modeInr,
            @JsonProperty("min_inr") Double minInr,
            @JsonProperty("max_inr") Double maxInr
    ) {
    }

    public record FareSearchItem(
            @JsonProperty("route_code") String routeCode,
            @JsonProperty("origin_code") String originCode,
            @JsonProperty("origin_airport") String originAirport,
            @JsonProperty("destination_code") String destinationCode,
            @JsonProperty("destination_airport") String destinationAirport,
            @JsonProperty("departure_date") LocalDate departureDate,
            @JsonProperty("flight_count") int flightCount,
            @JsonProperty("mean_inr") Double meanInr,
            @JsonProperty("median_inr") Double medianInr,
            @JsonProperty("mode_inr") Double modeInr,
            @JsonProperty("min_inr") Double minInr,
            @JsonProperty("max_inr") Double maxInr
    ) {
    }

    public record RouteComparisonItem(
            @JsonProperty("route_code") String routeCode,
            @JsonProperty("origin_code") String originCode,
            @JsonProperty("destination_code") String destinationCode,
            @JsonProperty("average_fare") Double averageFare,
            @JsonProperty("date_records") long dateRecords,
            @JsonProperty("total_flights") Long totalFlights
    ) {
    }
}
