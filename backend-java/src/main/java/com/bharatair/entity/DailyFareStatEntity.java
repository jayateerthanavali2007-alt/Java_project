package com.bharatair.entity;

import java.time.LocalDate;

/**
 * Represents a row in the Embedded H2 `daily_fare_stats` table.
 */
public record DailyFareStatEntity(
        long dailyId,
        long routeId,
        LocalDate departureDate,
        int flightCount,
        Double meanInr,
        Double medianInr,
        Double modeInr,
        Double stdDevInr,
        Double varianceInr,
        Double iqrInr,
        Double minInr,
        Double maxInr
) {
}
