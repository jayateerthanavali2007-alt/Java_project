package com.bharatair.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Shared validation and sanitization helpers ported from alerts.py and import_json.py.
 */
public final class ValidationUtil {

    public static final Pattern ROUTE_CODE_RE = Pattern.compile("^[A-Z]{3}-[A-Z]{3}$");
    public static final Pattern EMAIL_RE = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private ValidationUtil() {
    }

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_RE.matcher(email.trim()).matches();
    }

    public static boolean isValidRouteCode(String routeCode) {
        return routeCode != null && ROUTE_CODE_RE.matcher(routeCode.trim()).matches();
    }

    public static Integer cleanInt(Object value, Integer minVal) {
        if (value == null || value instanceof Boolean) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(String.valueOf(value).trim());
            if (!Double.isFinite(parsed)) {
                return null;
            }
            int num = (int) Math.round(parsed);
            if (minVal != null && num < minVal) {
                return null;
            }
            return num;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static Double cleanDouble(Object value, Double minVal) {
        if (value == null || value instanceof Boolean) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(String.valueOf(value).trim());
            if (!Double.isFinite(parsed)) {
                return null;
            }
            if (minVal != null && parsed < minVal) {
                return null;
            }
            return StatsMathUtil.round2(parsed);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static String cleanText(Object value, String fallback, int maxLen) {
        if (value == null) {
            return truncate(fallback, maxLen);
        }
        String text = String.valueOf(value).trim();
        String chosen = text.isEmpty() ? fallback : text;
        return truncate(chosen, maxLen);
    }

    public static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    public static LocalDateTime parseDateTime(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }
}
