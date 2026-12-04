package com.foodloop.backend.donation.exception;

import com.foodloop.backend.common.exception.ResourceNotFoundException;

import java.util.UUID;

/**
 * Exception thrown when a requested food donation cannot be found.
 */
public class FoodDonationNotFoundException extends ResourceNotFoundException {

    public FoodDonationNotFoundException(UUID donationId) {
        super("FoodDonation", "id", donationId);
    }

    public FoodDonationNotFoundException(String message) {
        super(message);
    }
}
