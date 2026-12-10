package com.bharatair.exception;

/**
 * Thrown when request parameters or payloads fail domain validation.
 */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
