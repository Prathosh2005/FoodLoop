package com.foodloop.backend.pickup.repository;

import java.util.UUID;

/**
 * Scalar projection holding only parent association IDs for a {@code Pickup},
 * used as an unlocked preflight lookup without hydrating JPA entities into the
 * Hibernate first-level persistence context.
 */
public interface PickupReferenceIds {

    UUID getDonationRequestId();

    UUID getFoodDonationId();
}
