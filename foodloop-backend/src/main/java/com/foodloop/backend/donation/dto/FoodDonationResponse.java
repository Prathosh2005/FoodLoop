package com.foodloop.backend.donation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Data Transfer Object representing food donation details in API responses.
 * Never exposes JPA entities directly or sensitive user/organisation credentials.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FoodDonationResponse {

    private UUID id;
    private String title;
    private String description;
    private FoodCategory foodCategory;
    private BigDecimal quantity;
    private BigDecimal remainingQuantity;
    private QuantityUnit quantityUnit;
    private LocalDateTime preparedAt;
    private LocalDateTime availableUntil;
    private String storageInstructions;
    private String allergenInformation;
    private Boolean foodSafetyConfirmed;
    private String pickupAddress;
    private DonationStatus status;
    private UUID providerOrganisationId;
    private String providerOrganisationName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public FoodDonationResponse() {
    }

    public FoodDonationResponse(
            UUID id,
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
            String pickupAddress,
            DonationStatus status,
            UUID providerOrganisationId,
            String providerOrganisationName,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this(
                id,
                title,
                description,
                foodCategory,
                quantity,
                quantity,
                quantityUnit,
                preparedAt,
                availableUntil,
                storageInstructions,
                allergenInformation,
                foodSafetyConfirmed,
                pickupAddress,
                status,
                providerOrganisationId,
                providerOrganisationName,
                createdAt,
                updatedAt
        );
    }

    public FoodDonationResponse(
            UUID id,
            String title,
            String description,
            FoodCategory foodCategory,
            BigDecimal quantity,
            BigDecimal remainingQuantity,
            QuantityUnit quantityUnit,
            LocalDateTime preparedAt,
            LocalDateTime availableUntil,
            String storageInstructions,
            String allergenInformation,
            Boolean foodSafetyConfirmed,
            String pickupAddress,
            DonationStatus status,
            UUID providerOrganisationId,
            String providerOrganisationName,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.foodCategory = foodCategory;
        this.quantity = quantity;
        this.remainingQuantity = remainingQuantity;
        this.quantityUnit = quantityUnit;
        this.preparedAt = preparedAt;
        this.availableUntil = availableUntil;
        this.storageInstructions = storageInstructions;
        this.allergenInformation = allergenInformation;
        this.foodSafetyConfirmed = foodSafetyConfirmed;
        this.pickupAddress = pickupAddress;
        this.status = status;
        this.providerOrganisationId = providerOrganisationId;
        this.providerOrganisationName = providerOrganisationName;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /**
     * Computes remaining donation quantity using BigDecimal arithmetic and clamps below-zero values to zero.
     *
     * @param totalQuantity    total donation quantity
     * @param approvedQuantity sum of APPROVED donation request quantities (null treated as zero)
     * @return non-negative remaining quantity
     */
    public static BigDecimal calculateRemainingQuantity(BigDecimal totalQuantity, BigDecimal approvedQuantity) {
        if (totalQuantity == null) {
            return null;
        }
        BigDecimal reserved = (approvedQuantity == null || approvedQuantity.compareTo(BigDecimal.ZERO) < 0)
                ? BigDecimal.ZERO
                : approvedQuantity;
        BigDecimal remaining = totalQuantity.subtract(reserved);
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(Math.max(0, totalQuantity.scale()), RoundingMode.UNNECESSARY);
        }
        return remaining;
    }

    /**
     * Maps a FoodDonation entity to a safe FoodDonationResponse DTO with zero approved reservations assumed.
     * Only exposes provider organisation ID and public display name.
     *
     * @param donation Source FoodDonation entity
     * @return FoodDonationResponse DTO or null if input is null
     */
    public static FoodDonationResponse fromEntity(FoodDonation donation) {
        return fromEntity(donation, BigDecimal.ZERO);
    }

    /**
     * Maps a FoodDonation entity and persisted approved-request sum to a safe FoodDonationResponse DTO.
     *
     * @param donation         Source FoodDonation entity
     * @param approvedQuantity Sum of APPROVED request quantities for this donation
     * @return FoodDonationResponse DTO or null if donation is null
     */
    public static FoodDonationResponse fromEntity(FoodDonation donation, BigDecimal approvedQuantity) {
        if (donation == null) {
            return null;
        }

        UUID orgId = null;
        String orgName = null;
        if (donation.getProviderOrganisation() != null) {
            orgId = donation.getProviderOrganisation().getId();
            orgName = donation.getProviderOrganisation().getName();
        }

        BigDecimal remaining = calculateRemainingQuantity(donation.getQuantity(), approvedQuantity);

        return new FoodDonationResponse(
                donation.getId(),
                donation.getTitle(),
                donation.getDescription(),
                donation.getFoodCategory(),
                donation.getQuantity(),
                remaining,
                donation.getQuantityUnit(),
                donation.getPreparedAt(),
                donation.getAvailableUntil(),
                donation.getStorageInstructions(),
                donation.getAllergenInformation(),
                donation.getFoodSafetyConfirmed(),
                donation.getPickupAddress(),
                donation.getStatus(),
                orgId,
                orgName,
                donation.getCreatedAt(),
                donation.getUpdatedAt()
        );
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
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

    public BigDecimal getRemainingQuantity() {
        return remainingQuantity;
    }

    public void setRemainingQuantity(BigDecimal remainingQuantity) {
        this.remainingQuantity = remainingQuantity;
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

    public DonationStatus getStatus() {
        return status;
    }

    public void setStatus(DonationStatus status) {
        this.status = status;
    }

    public UUID getProviderOrganisationId() {
        return providerOrganisationId;
    }

    public void setProviderOrganisationId(UUID providerOrganisationId) {
        this.providerOrganisationId = providerOrganisationId;
    }

    public String getProviderOrganisationName() {
        return providerOrganisationName;
    }

    public void setProviderOrganisationName(String providerOrganisationName) {
        this.providerOrganisationName = providerOrganisationName;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
