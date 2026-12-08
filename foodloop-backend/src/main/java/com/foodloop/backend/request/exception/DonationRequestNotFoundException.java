package com.foodloop.backend.request.exception;

import com.foodloop.backend.common.exception.ResourceNotFoundException;

import java.util.UUID;

/**
 * Exception thrown when a requested donation request cannot be found or is not accessible to the caller.
 */
public class DonationRequestNotFoundException extends ResourceNotFoundException {

    public DonationRequestNotFoundException(UUID requestId) {
        super("DonationRequest", "id", requestId);
    }

    public DonationRequestNotFoundException(String message) {
        super(message);
    }
}
