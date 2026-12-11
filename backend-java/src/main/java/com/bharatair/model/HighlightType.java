package com.bharatair.model;

import java.util.Locale;

/**
 * Distinguishes cheapest and highest flight highlight records per route and departure date.
 */
public enum HighlightType {
    CHEAPEST("cheapest"),
    HIGHEST("highest");

    private final String code;

    HighlightType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static HighlightType fromCode(String raw) {
        if (raw == null) {
            return CHEAPEST;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (HighlightType type : values()) {
            if (type.code.equals(normalized)) {
                return type;
            }
        }
        return CHEAPEST;
    }
}
