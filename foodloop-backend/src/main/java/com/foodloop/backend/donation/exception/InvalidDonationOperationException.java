package com.foodloop.backend.donation.exception;

/**
 * Exception thrown when a food donation operation violates domain or lifecycle business rules
 * (e.g., editing a non-DRAFT donation, publishing without safety confirmation, or invalid status transition).
 */
public class InvalidDonationOperationException extends RuntimeException {

    public InvalidDonationOperationException(String message) {
        super(message);
    }

    public InvalidDonationOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
