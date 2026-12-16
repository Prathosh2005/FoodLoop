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
 * Detailed safe API response DTO for a Pickup.
 * Never exposes JPA entities, credentials, internal @Version fields, or Module 6 completion timestamps.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PickupResponse {

    private UUID id;
    private UUID donationRequestId;
    private UUID foodDonationId;
    private String donationTitle;
    private BigDecimal requestedQuantity;
    private QuantityUnit quantityUnit;
    private UUID providerOrganisationId;
    private String providerOrganisationName;
    private UUID ngoOrganisationId;
    private String ngoOrganisationName;
    private LocalDateTime scheduledPickupAt;
    private String collectionAddress;
    private String pickupInstructions;
    private PickupStatus status;
    private String statusReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public PickupResponse() {
    }

    public PickupResponse(
            UUID id,
            UUID donationRequestId,
            UUID foodDonationId,
            String donationTitle,
            BigDecimal requestedQuantity,
            QuantityUnit quantityUnit,
            UUID providerOrganisationId,
            String providerOrganisationName,
            UUID ngoOrganisationId,
            String ngoOrganisationName,
            LocalDateTime scheduledPickupAt,
            String collectionAddress,
            String pickupInstructions,
            PickupStatus status,
            String statusReason,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.donationRequestId = donationRequestId;
        this.foodDonationId = foodDonationId;
        this.donationTitle = donationTitle;
        this.requestedQuantity = requestedQuantity;
        this.quantityUnit = quantityUnit;
        this.providerOrganisationId = providerOrganisationId;
        this.providerOrganisationName = providerOrganisationName;
        this.ngoOrganisationId = ngoOrganisationId;
        this.ngoOrganisationName = ngoOrganisationName;
        this.scheduledPickupAt = scheduledPickupAt;
        this.collectionAddress = collectionAddress;
        this.pickupInstructions = pickupInstructions;
        this.status = status;
        this.statusReason = statusReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static PickupResponse fromEntity(Pickup pickup) {
        if (pickup == null) {
            return null;
        }

        UUID requestId = null;
        UUID donationId = null;
        String donationTitle = null;
        BigDecimal requestedQuantity = null;
        QuantityUnit quantityUnit = null;
        UUID providerId = null;
        String providerName = null;
        UUID ngoId = null;
        String ngoName = null;

        DonationRequest request = pickup.getDonationRequest();
        if (request != null) {
            requestId = request.getId();
            requestedQuantity = request.getRequestedQuantity();
            quantityUnit = request.getQuantityUnit();

            Organisation ngo = request.getNgoOrganisation();
            if (ngo != null) {
                ngoId = ngo.getId();
                ngoName = ngo.getName();
            }

            FoodDonation donation = request.getFoodDonation();
            if (donation != null) {
                donationId = donation.getId();
                donationTitle = donation.getTitle();
                Organisation provider = donation.getProviderOrganisation();
                if (provider != null) {
                    providerId = provider.getId();
                    providerName = provider.getName();
                }
            }
        }

        return new PickupResponse(
                pickup.getId(),
                requestId,
                donationId,
                donationTitle,
                requestedQuantity,
                quantityUnit,
                providerId,
                providerName,
                ngoId,
                ngoName,
                pickup.getScheduledPickupAt(),
                pickup.getCollectionAddress(),
                pickup.getPickupInstructions(),
                pickup.getStatus(),
                pickup.getStatusReason(),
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

    public UUID getNgoOrganisationId() {
        return ngoOrganisationId;
    }

    public void setNgoOrganisationId(UUID ngoOrganisationId) {
        this.ngoOrganisationId = ngoOrganisationId;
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

    public String getPickupInstructions() {
        return pickupInstructions;
    }

    public void setPickupInstructions(String pickupInstructions) {
        this.pickupInstructions = pickupInstructions;
    }

    public PickupStatus getStatus() {
        return status;
    }

    public void setStatus(PickupStatus status) {
        this.status = status;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public void setStatusReason(String statusReason) {
        this.statusReason = statusReason;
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
