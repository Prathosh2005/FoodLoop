package com.foodloop.backend.donation.entity;

import com.foodloop.backend.common.base.BaseEntity;
import com.foodloop.backend.organization.entity.Organisation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entity representing a surplus food donation created by a food PROVIDER organisation.
 * New donations default to DRAFT status and require explicit food safety confirmation
 * and valid timing windows before becoming available for NGO collection.
 */
@Entity
@Table(
        name = "food_donations",
        indexes = {
                @Index(name = "idx_food_donations_provider_org", columnList = "provider_organisation_id"),
                @Index(name = "idx_food_donations_status", columnList = "status"),
                @Index(name = "idx_food_donations_available_until", columnList = "available_until"),
                @Index(name = "idx_food_donations_status_available_until", columnList = "status, available_until")
        }
)
public class FoodDonation extends BaseEntity {

    @NotBlank(message = "Donation title is required")
    @Size(min = 2, max = 200, message = "Donation title must be between 2 and 200 characters")
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Size(max = 2000, message = "Description cannot exceed 2000 characters")
    @Column(name = "description", length = 2000)
    private String description;

    @NotNull(message = "Food category is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "food_category", nullable = false, length = 50)
    private FoodCategory foodCategory;

    @NotNull(message = "Quantity is required")
    @Positive(message = "Quantity must be greater than zero")
    @Digits(integer = 8, fraction = 2, message = "Quantity must have at most 8 integer digits and 2 decimal places")
    @Column(name = "quantity", nullable = false, precision = 10, scale = 2)
    private BigDecimal quantity;

    @NotNull(message = "Quantity unit is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "quantity_unit", nullable = false, length = 30)
    private QuantityUnit quantityUnit;

    @NotNull(message = "Preparation time is required")
    @Column(name = "prepared_at", nullable = false)
    private LocalDateTime preparedAt;

    @NotNull(message = "Collection deadline is required")
    @Column(name = "available_until", nullable = false)
    private LocalDateTime availableUntil;

    @Size(max = 500, message = "Storage instructions cannot exceed 500 characters")
    @Column(name = "storage_instructions", length = 500)
    private String storageInstructions;

    @Size(max = 500, message = "Allergen information cannot exceed 500 characters")
    @Column(name = "allergen_information", length = 500)
    private String allergenInformation;

    @NotNull(message = "Food safety confirmation must be explicitly recorded")
    @Column(name = "food_safety_confirmed", nullable = false)
    private Boolean foodSafetyConfirmed;

    @NotBlank(message = "Pickup address is required")
    @Size(max = 500, message = "Pickup address cannot exceed 500 characters")
    @Column(name = "pickup_address", nullable = false, length = 500)
    private String pickupAddress;

    @NotNull(message = "Donation status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private DonationStatus status;

    /**
     * Unidirectional ManyToOne association to the provider Organisation.
     * No cascade delete is configured to protect the organisation record.
     */
    @NotNull(message = "Provider organisation is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "provider_organisation_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_food_donations_provider_organisation")
    )
    private Organisation providerOrganisation;

    @Version
    @Column(name = "version")
    private Long version;

    protected FoodDonation() {
        super();
        this.status = DonationStatus.DRAFT;
    }

    public FoodDonation(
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
            Organisation providerOrganisation
    ) {
        super();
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
        this.status = status != null ? status : DonationStatus.DRAFT;
        this.providerOrganisation = providerOrganisation;
    }

    /**
     * Validates that the collection deadline is strictly after the preparation time.
     *
     * @return true if preparedAt or availableUntil is null (validated separately) or availableUntil is after preparedAt
     */
    @AssertTrue(message = "Collection deadline must be after preparation time")
    public boolean isCollectionDeadlineAfterPreparedAt() {
        if (preparedAt == null || availableUntil == null) {
            return true;
        }
        return availableUntil.isAfter(preparedAt);
    }

    /**
     * Transitions the donation to a valid next status while enforcing domain invariants.
     *
     * @param targetStatus desired next status
     * @throws IllegalArgumentException if targetStatus is null
     * @throws IllegalStateException    if the transition is invalid or prerequisites are not met
     */
    public void transitionStatus(DonationStatus targetStatus) {
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target donation status cannot be null");
        }
        if (!this.status.canTransitionTo(targetStatus)) {
            throw new IllegalStateException(
                    "Invalid donation status transition from " + this.status + " to " + targetStatus
            );
        }
        if (targetStatus == DonationStatus.AVAILABLE) {
            if (!Boolean.TRUE.equals(this.foodSafetyConfirmed)) {
                throw new IllegalStateException(
                        "Cannot publish donation without confirmed food safety"
                );
            }
            if (this.quantity == null || this.quantity.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException(
                        "Cannot publish donation with non-positive quantity"
                );
            }
            if (!isCollectionDeadlineAfterPreparedAt() || this.preparedAt == null || this.availableUntil == null) {
                throw new IllegalStateException(
                        "Cannot publish donation without a valid collection deadline after preparation time"
                );
            }
        }
        this.status = targetStatus;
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

    public boolean isFoodSafetyConfirmed() {
        return Boolean.TRUE.equals(foodSafetyConfirmed);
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

    public Organisation getProviderOrganisation() {
        return providerOrganisation;
    }

    public void setProviderOrganisation(Organisation providerOrganisation) {
        this.providerOrganisation = providerOrganisation;
    }

    public Long getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return "FoodDonation{" +
                "id=" + getId() +
                ", title='" + title + '\'' +
                ", foodCategory=" + foodCategory +
                ", quantity=" + quantity +
                ", quantityUnit=" + quantityUnit +
                ", preparedAt=" + preparedAt +
                ", availableUntil=" + availableUntil +
                ", foodSafetyConfirmed=" + foodSafetyConfirmed +
                ", status=" + status +
                ", providerOrganisationId=" + (providerOrganisation != null ? providerOrganisation.getId() : "none") +
                '}';
    }
}
