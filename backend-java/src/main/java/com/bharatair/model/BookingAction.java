package com.bharatair.model;

/**
 * Booking timing advice returned by the recommendation engine.
 */
public enum BookingAction {
    BOOK_NOW("Book Now"),
    WAIT("Wait"),
    PRICE_UNCERTAIN("Price Uncertain");

    private final String label;

    BookingAction(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
