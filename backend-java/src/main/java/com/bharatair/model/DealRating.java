package com.bharatair.model;

/**
 * Classification of an evaluated fare relative to historical route benchmarks.
 */
public enum DealRating {
    GREAT_DEAL("Great Deal"),
    FAIR_PRICE("Fair Price"),
    EXPENSIVE("Expensive"),
    NOT_ENOUGH_DATA("Not Enough Data");

    private final String label;

    DealRating(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
