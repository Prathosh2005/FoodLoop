package com.foodloop.backend.request.exception;

/**
 * Exception thrown when approving a donation request fails because the remaining unreserved
 * donation quantity is insufficient (mapped to HTTP 409 Conflict).
 */
public class InsufficientDonationQuantityException extends RuntimeException {

    public InsufficientDonationQuantityException(String message) {
        super(message);
    }

    public InsufficientDonationQuantityException(String message, Throwable cause) {
        super(message, cause);
    }
}
