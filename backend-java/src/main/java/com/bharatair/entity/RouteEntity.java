package com.bharatair.entity;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Represents a row in the Embedded H2 `routes` table.
 */
public record RouteEntity(
        @JsonProperty("route_id") long routeId,
        @JsonProperty("route_code") String routeCode,
        @JsonProperty("origin_code") String originCode,
        @JsonProperty("origin_airport") String originAirport,
        @JsonProperty("destination_code") String destinationCode,
        @JsonProperty("destination_airport") String destinationAirport
) {
}
