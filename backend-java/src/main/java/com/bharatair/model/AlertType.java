package com.bharatair.model;

import com.bharatair.exception.BadRequestException;
import java.util.Locale;

/**
 * Supported price alert trigger rules stored in the `price_alerts` table.
 */
public enum AlertType {
    TARGET_FARE("target_fare", "Target Fare (<= INR)"),
    PERCENT_DROP("percent_drop", "Percentage Drop (>= %)");

    private final String code;
    private final String displayLabel;

    AlertType(String code, String displayLabel) {
        this.code = code;
        this.displayLabel = displayLabel;
    }

    public String code() {
        return code;
    }

    public String displayLabel() {
        return displayLabel;
    }

    public static AlertType fromCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("alert_type must be 'target_fare' or 'percent_drop'.");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (AlertType type : values()) {
            if (type.code.equals(normalized)) {
                return type;
            }
        }
        throw new BadRequestException("alert_type must be 'target_fare' or 'percent_drop'.");
    }
}
