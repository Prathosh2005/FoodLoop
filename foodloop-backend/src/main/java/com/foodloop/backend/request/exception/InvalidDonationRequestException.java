package com.foodloop.backend.request.exception;

/**
 * Exception thrown when a donation request operation violates domain or lifecycle validation rules.
 */
public class InvalidDonationRequestException extends RuntimeException {

    public InvalidDonationRequestException(String message) {
        super(message);
    }

    public InvalidDonationRequestException(String message, Throwable cause) {
        super(message, cause);
    }
}
