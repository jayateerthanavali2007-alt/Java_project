package com.bharatair.exception;

/**
 * Thrown when a requested route or alert does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
