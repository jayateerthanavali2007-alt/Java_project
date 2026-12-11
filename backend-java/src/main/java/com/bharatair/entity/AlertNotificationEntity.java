package com.bharatair.entity;

import java.time.LocalDateTime;

/**
 * Represents a row in the Embedded H2 `alert_notifications` table.
 */
public record AlertNotificationEntity(
        long notificationId,
        long alertId,
        int observedFareInr,
        String triggerReason,
        String status,
        String errorMessage,
        LocalDateTime sentAt
) {
}
