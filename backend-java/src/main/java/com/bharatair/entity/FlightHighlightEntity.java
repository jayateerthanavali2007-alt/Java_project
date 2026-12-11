package com.bharatair.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Represents a row in the Embedded H2 `flight_highlights` table.
 */
public record FlightHighlightEntity(
        long highlightId,
        long routeId,
        LocalDate departureDate,
        String highlightType,
        String airline,
        String flightNumber,
        String aircraftModel,
        String fromAirport,
        String toAirport,
        double fareInr,
        Double co2Kg,
        LocalDateTime departureTime,
        LocalDateTime arrivalTime,
        int durationMin
) {
}
