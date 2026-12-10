package com.bharatair.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Statistical math and formatting utilities matching NumPy/Python calculations.
 */
public final class StatsMathUtil {

    private StatsMathUtil() {
    }

    public static double round(double value, int scale) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return BigDecimal.valueOf(value)
                .setScale(scale, RoundingMode.HALF_UP)
                .doubleValue();
    }

    public static double round1(double value) {
        return round(value, 1);
    }

    public static double round2(double value) {
        return round(value, 2);
    }

    public static double round4(double value) {
        return round(value, 4);
    }

    public static double mean(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return 0.0;
        }
        double sum = 0.0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.size();
    }

    public static double median(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return 0.0;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        if (n % 2 == 1) {
            return sorted.get(n / 2);
        }
        return (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }

    /**
     * Linear-interpolated percentile matching NumPy's default np.percentile behavior.
     */
    public static double percentileLinear(List<Double> values, double percentile) {
        if (values == null || values.isEmpty()) {
            return 0.0;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        if (n == 1) {
            return sorted.get(0);
        }
        double pos = (percentile / 100.0) * (n - 1);
        int lo = (int) Math.floor(pos);
        int hi = (int) Math.ceil(pos);
        if (lo == hi) {
            return sorted.get(lo);
        }
        double weight = pos - lo;
        return sorted.get(lo) * (1.0 - weight) + sorted.get(hi) * weight;
    }

    /**
     * Sample standard deviation (ddof = 1) matching np.std(values, ddof=1).
     */
    public static double sampleStdDev(List<Double> values) {
        if (values == null || values.size() <= 1) {
            return 0.0;
        }
        double avg = mean(values);
        double sqSum = 0.0;
        for (double v : values) {
            double diff = v - avg;
            sqSum += diff * diff;
        }
        return Math.sqrt(sqSum / (values.size() - 1));
    }

    public static double min(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).min().orElse(0.0);
    }

    public static double max(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
    }

    public static String formatCommaInt(double value) {
        return String.format(Locale.US, "%,d", Math.round(value));
    }

    public static String formatCommaInt(long value) {
        return String.format(Locale.US, "%,d", value);
    }
}
