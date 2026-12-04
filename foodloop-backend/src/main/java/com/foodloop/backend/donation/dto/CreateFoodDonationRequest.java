package com.foodloop.backend.donation.dto;

import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Request DTO for creating a new food donation listing.
 * Initial status is controlled server-side (defaulting to DRAFT),
 * and provider organisation is derived from the authenticated user.
 */
public class CreateFoodDonationRequest extends BaseFoodDonationRequest {

    public CreateFoodDonationRequest() {
        super();
    }

    public CreateFoodDonationRequest(
            String title,
            String description,
            FoodCategory foodCategory,
            BigDecimal quantity,
            QuantityUnit quantityUnit,
            LocalDateTime preparedAt,
            LocalDateTime availableUntil,
            String storageInstructions,
            String allergenInformation,
            Boolean foodSafetyConfirmed,
            String pickupAddress
    ) {
        super(
                title,
                description,
                foodCategory,
                quantity,
                quantityUnit,
                preparedAt,
                availableUntil,
                storageInstructions,
                allergenInformation,
                foodSafetyConfirmed,
                pickupAddress
        );
    }
}
