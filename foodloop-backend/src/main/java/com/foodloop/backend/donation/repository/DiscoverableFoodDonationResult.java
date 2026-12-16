package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.FoodDonation;

import java.math.BigDecimal;

/**
 * Projection pairing a discoverable {@link FoodDonation} with its persisted sum of
 * {@code APPROVED} donation request quantities.
 */
public record DiscoverableFoodDonationResult(
        FoodDonation donation,
        BigDecimal approvedQuantity
) {
}
