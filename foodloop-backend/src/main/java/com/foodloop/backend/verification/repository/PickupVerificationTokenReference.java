package com.foodloop.backend.verification.repository;

import java.util.UUID;

/**
 * Scalar projection resolving parent association IDs from a verification token hash
 * without hydrating any JPA entities into Hibernate's first-level persistence context.
 */
public interface PickupVerificationTokenReference {

    UUID getTokenId();

    UUID getPickupId();

    UUID getDonationRequestId();

    UUID getFoodDonationId();
}
