package com.foodloop.backend.pickup.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.request.entity.DonationRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Compact summary DTO used for paginated pickup listings.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PickupSummaryResponse {

    private UUID id;
    private UUID donationRequestId;
    private UUID foodDonationId;
    private String donationTitle;
    private BigDecimal requestedQuantity;
    private QuantityUnit quantityUnit;
    private String providerOrganisationName;
    private String ngoOrganisationName;
    private LocalDateTime scheduledPickupAt;
    private String collectionAddress;
    private PickupStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public PickupSummaryResponse() {
    }

    public PickupSummaryResponse(
            UUID id,
            UUID donationRequestId,
            UUID foodDonationId,
            String donationTitle,
            BigDecimal requestedQuantity,
            QuantityUnit quantityUnit,
            String providerOrganisationName,
            String ngoOrganisationName,
            LocalDateTime scheduledPickupAt,
            String collectionAddress,
            PickupStatus status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.donationRequestId = donationRequestId;
        this.foodDonationId = foodDonationId;
        this.donationTitle = donationTitle;
        this.requestedQuantity = requestedQuantity;
        this.quantityUnit = quantityUnit;
        this.providerOrganisationName = providerOrganisationName;
        this.ngoOrganisationName = ngoOrganisationName;
        this.scheduledPickupAt = scheduledPickupAt;
        this.collectionAddress = collectionAddress;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static PickupSummaryResponse fromEntity(Pickup pickup) {
        if (pickup == null) {
            return null;
        }

        UUID requestId = null;
        UUID donationId = null;
        String donationTitle = null;
        BigDecimal requestedQuantity = null;
        QuantityUnit quantityUnit = null;
        String providerName = null;
        String ngoName = null;

        DonationRequest request = pickup.getDonationRequest();
        if (request != null) {
            requestId = request.getId();
            requestedQuantity = request.getRequestedQuantity();
            quantityUnit = request.getQuantityUnit();

            Organisation ngo = request.getNgoOrganisation();
            if (ngo != null) {
                ngoName = ngo.getName();
            }

            FoodDonation donation = request.getFoodDonation();
            if (donation != null) {
                donationId = donation.getId();
                donationTitle = donation.getTitle();
                Organisation provider = donation.getProviderOrganisation();
                if (provider != null) {
                    providerName = provider.getName();
                }
            }
        }

        return new PickupSummaryResponse(
                pickup.getId(),
                requestId,
                donationId,
                donationTitle,
                requestedQuantity,
                quantityUnit,
                providerName,
                ngoName,
                pickup.getScheduledPickupAt(),
                pickup.getCollectionAddress(),
                pickup.getStatus(),
                pickup.getCreatedAt(),
                pickup.getUpdatedAt()
        );
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getDonationRequestId() {
        return donationRequestId;
    }

    public void setDonationRequestId(UUID donationRequestId) {
        this.donationRequestId = donationRequestId;
    }

    public UUID getFoodDonationId() {
        return foodDonationId;
    }

    public void setFoodDonationId(UUID foodDonationId) {
        this.foodDonationId = foodDonationId;
    }

    public String getDonationTitle() {
        return donationTitle;
    }

    public void setDonationTitle(String donationTitle) {
        this.donationTitle = donationTitle;
    }

    public BigDecimal getRequestedQuantity() {
        return requestedQuantity;
    }

    public void setRequestedQuantity(BigDecimal requestedQuantity) {
        this.requestedQuantity = requestedQuantity;
    }

    public QuantityUnit getQuantityUnit() {
        return quantityUnit;
    }

    public void setQuantityUnit(QuantityUnit quantityUnit) {
        this.quantityUnit = quantityUnit;
    }

    public String getProviderOrganisationName() {
        return providerOrganisationName;
    }

    public void setProviderOrganisationName(String providerOrganisationName) {
        this.providerOrganisationName = providerOrganisationName;
    }

    public String getNgoOrganisationName() {
        return ngoOrganisationName;
    }

    public void setNgoOrganisationName(String ngoOrganisationName) {
        this.ngoOrganisationName = ngoOrganisationName;
    }

    public LocalDateTime getScheduledPickupAt() {
        return scheduledPickupAt;
    }

    public void setScheduledPickupAt(LocalDateTime scheduledPickupAt) {
        this.scheduledPickupAt = scheduledPickupAt;
    }

    public String getCollectionAddress() {
        return collectionAddress;
    }

    public void setCollectionAddress(String collectionAddress) {
        this.collectionAddress = collectionAddress;
    }

    public PickupStatus getStatus() {
        return status;
    }

    public void setStatus(PickupStatus status) {
        this.status = status;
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
