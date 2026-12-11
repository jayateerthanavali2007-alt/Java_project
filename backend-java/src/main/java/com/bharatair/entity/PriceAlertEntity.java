package com.bharatair.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Represents a row in the Embedded H2 `price_alerts` table.
 */
public record PriceAlertEntity(
        long alertId,
        String clientId,
        String customerEmail,
        String routeCode,
        String originCode,
        String destinationCode,
        LocalDate travelDate,
        String alertType,
        Integer targetFareInr,
        Double percentDrop,
        Integer baselineFareInr,
        boolean isActive,
        LocalDateTime lastCheckedAt,
        Integer lastObservedFareInr,
        Integer lastTriggeredFareInr,
        LocalDateTime lastNotifiedAt,
        String notificationStatus,
        LocalDateTime createdAt
) {
}
