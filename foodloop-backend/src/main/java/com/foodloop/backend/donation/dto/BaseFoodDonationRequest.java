package com.foodloop.backend.donation.dto;

import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Shared base request DTO containing validated fields for creating or updating a food donation.
 */
public abstract class BaseFoodDonationRequest {

    @NotBlank(message = "Donation title is required")
    @Size(min = 2, max = 200, message = "Donation title must be between 2 and 200 characters")
    private String title;

    @Size(max = 2000, message = "Description cannot exceed 2000 characters")
    private String description;

    @NotNull(message = "Food category is required")
    private FoodCategory foodCategory;

    @NotNull(message = "Quantity is required")
    @Positive(message = "Quantity must be greater than zero")
    @Digits(integer = 8, fraction = 2, message = "Quantity must have at most 8 integer digits and 2 decimal places")
    private BigDecimal quantity;

    @NotNull(message = "Quantity unit is required")
    private QuantityUnit quantityUnit;

    @NotNull(message = "Preparation time is required")
    private LocalDateTime preparedAt;

    @NotNull(message = "Collection deadline is required")
    private LocalDateTime availableUntil;

    @Size(max = 500, message = "Storage instructions cannot exceed 500 characters")
    private String storageInstructions;

    @Size(max = 500, message = "Allergen information cannot exceed 500 characters")
    private String allergenInformation;

    @NotNull(message = "Food safety confirmation must be explicitly recorded")
    private Boolean foodSafetyConfirmed;

    @NotBlank(message = "Pickup address is required")
    @Size(max = 500, message = "Pickup address cannot exceed 500 characters")
    private String pickupAddress;

    protected BaseFoodDonationRequest() {
    }

    protected BaseFoodDonationRequest(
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
        this.title = title;
        this.description = description;
        this.foodCategory = foodCategory;
        this.quantity = quantity;
        this.quantityUnit = quantityUnit;
        this.preparedAt = preparedAt;
        this.availableUntil = availableUntil;
        this.storageInstructions = storageInstructions;
        this.allergenInformation = allergenInformation;
        this.foodSafetyConfirmed = foodSafetyConfirmed;
        this.pickupAddress = pickupAddress;
    }

    /**
     * Validates that the collection deadline is strictly after the preparation time.
     *
     * @return true if either timestamp is null (handled by @NotNull) or availableUntil is after preparedAt
     */
    @AssertTrue(message = "Collection deadline must be after preparation time")
    public boolean isCollectionDeadlineAfterPreparedAt() {
        if (preparedAt == null || availableUntil == null) {
            return true;
        }
        return availableUntil.isAfter(preparedAt);
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public FoodCategory getFoodCategory() {
        return foodCategory;
    }

    public void setFoodCategory(FoodCategory foodCategory) {
        this.foodCategory = foodCategory;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public QuantityUnit getQuantityUnit() {
        return quantityUnit;
    }

    public void setQuantityUnit(QuantityUnit quantityUnit) {
        this.quantityUnit = quantityUnit;
    }

    public LocalDateTime getPreparedAt() {
        return preparedAt;
    }

    public void setPreparedAt(LocalDateTime preparedAt) {
        this.preparedAt = preparedAt;
    }

    public LocalDateTime getAvailableUntil() {
        return availableUntil;
    }

    public void setAvailableUntil(LocalDateTime availableUntil) {
        this.availableUntil = availableUntil;
    }

    public String getStorageInstructions() {
        return storageInstructions;
    }

    public void setStorageInstructions(String storageInstructions) {
        this.storageInstructions = storageInstructions;
    }

    public String getAllergenInformation() {
        return allergenInformation;
    }

    public void setAllergenInformation(String allergenInformation) {
        this.allergenInformation = allergenInformation;
    }

    public Boolean getFoodSafetyConfirmed() {
        return foodSafetyConfirmed;
    }

    public void setFoodSafetyConfirmed(Boolean foodSafetyConfirmed) {
        this.foodSafetyConfirmed = foodSafetyConfirmed;
    }

    public String getPickupAddress() {
        return pickupAddress;
    }

    public void setPickupAddress(String pickupAddress) {
        this.pickupAddress = pickupAddress;
    }
}
