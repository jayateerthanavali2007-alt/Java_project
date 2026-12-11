package com.bharatair.model;

import java.util.Locale;

/**
 * Lifecycle status of a price alert and its notification delivery attempts.
 */
public enum NotificationStatus {
    PENDING("pending"),
    MONITORING("monitoring"),
    SENT("sent"),
    FAILED("failed"),
    SKIPPED_DUPLICATE("skipped_duplicate"),
    INACTIVE("inactive");

    private final String code;

    NotificationStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static NotificationStatus fromCode(String raw) {
        if (raw == null) {
            return PENDING;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (NotificationStatus status : values()) {
            if (status.code.equals(normalized)) {
                return status;
            }
        }
        return PENDING;
    }
}
