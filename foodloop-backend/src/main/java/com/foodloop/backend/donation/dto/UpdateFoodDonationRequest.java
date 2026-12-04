package com.foodloop.backend.donation.dto;

import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Request DTO for updating an existing food donation listing.
 */
public class UpdateFoodDonationRequest extends BaseFoodDonationRequest {

    public UpdateFoodDonationRequest() {
        super();
    }

    public UpdateFoodDonationRequest(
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
