package com.foodloop.backend.pickup.exception;

import com.foodloop.backend.common.exception.ResourceNotFoundException;

import java.util.UUID;

/**
 * Exception thrown when a requested pickup cannot be found or is not accessible to the caller.
 */
public class PickupNotFoundException extends ResourceNotFoundException {

    public PickupNotFoundException(UUID pickupId) {
        super("Pickup", "id", pickupId);
    }

    public PickupNotFoundException(String message) {
        super(message);
    }
}
