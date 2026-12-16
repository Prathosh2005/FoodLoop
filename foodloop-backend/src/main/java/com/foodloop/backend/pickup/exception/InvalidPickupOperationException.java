package com.foodloop.backend.pickup.exception;

/**
 * Exception thrown when a pickup operation violates domain, scheduling, or lifecycle validation rules.
 */
public class InvalidPickupOperationException extends RuntimeException {

    public InvalidPickupOperationException(String message) {
        super(message);
    }

    public InvalidPickupOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
