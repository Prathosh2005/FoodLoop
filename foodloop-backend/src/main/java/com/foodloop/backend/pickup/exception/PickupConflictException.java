package com.foodloop.backend.pickup.exception;

/**
 * Exception thrown when a pickup operation conflicts with existing active/completed pickup state
 * or concurrent state changes (mapped to HTTP 409 Conflict).
 */
public class PickupConflictException extends RuntimeException {

    public PickupConflictException(String message) {
        super(message);
    }

    public PickupConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
