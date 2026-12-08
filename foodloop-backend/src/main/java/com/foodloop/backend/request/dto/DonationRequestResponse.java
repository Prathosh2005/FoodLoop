package com.foodloop.backend.request.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Detailed safe API response DTO for a DonationRequest.
 * Never exposes JPA entity graphs or sensitive organisation/user credentials.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DonationRequestResponse {

    private UUID id;
    private UUID foodDonationId;
    private String donationTitle;
    private FoodCategory foodCategory;
    private BigDecimal donationTotalQuantity;
    private UUID ngoOrganisationId;
    private String ngoOrganisationName;
    private UUID providerOrganisationId;
    private String providerOrganisationName;
    private BigDecimal requestedQuantity;
    private QuantityUnit quantityUnit;
    private DonationRequestStatus status;
    private String message;
    private String providerResponse;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public DonationRequestResponse() {
    }

    public DonationRequestResponse(
            UUID id,
            UUID foodDonationId,
            String donationTitle,
            FoodCategory foodCategory,
            BigDecimal donationTotalQuantity,
            UUID ngoOrganisationId,
            String ngoOrganisationName,
            UUID providerOrganisationId,
            String providerOrganisationName,
            BigDecimal requestedQuantity,
            QuantityUnit quantityUnit,
            DonationRequestStatus status,
            String message,
            String providerResponse,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.foodDonationId = foodDonationId;
        this.donationTitle = donationTitle;
        this.foodCategory = foodCategory;
        this.donationTotalQuantity = donationTotalQuantity;
        this.ngoOrganisationId = ngoOrganisationId;
        this.ngoOrganisationName = ngoOrganisationName;
        this.providerOrganisationId = providerOrganisationId;
        this.providerOrganisationName = providerOrganisationName;
        this.requestedQuantity = requestedQuantity;
        this.quantityUnit = quantityUnit;
        this.status = status;
        this.message = message;
        this.providerResponse = providerResponse;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static DonationRequestResponse fromEntity(DonationRequest request) {
        if (request == null) {
            return null;
        }

        UUID donationId = null;
        String title = null;
        FoodCategory category = null;
        BigDecimal totalQty = null;
        UUID providerId = null;
        String providerName = null;

        FoodDonation donation = request.getFoodDonation();
        if (donation != null) {
            donationId = donation.getId();
            title = donation.getTitle();
            category = donation.getFoodCategory();
            totalQty = donation.getQuantity();
            Organisation provider = donation.getProviderOrganisation();
            if (provider != null) {
                providerId = provider.getId();
                providerName = provider.getName();
            }
        }

        UUID ngoId = null;
        String ngoName = null;
        Organisation ngo = request.getNgoOrganisation();
        if (ngo != null) {
            ngoId = ngo.getId();
            ngoName = ngo.getName();
        }

        return new DonationRequestResponse(
                request.getId(),
                donationId,
                title,
                category,
                totalQty,
                ngoId,
                ngoName,
                providerId,
                providerName,
                request.getRequestedQuantity(),
                request.getQuantityUnit(),
                request.getStatus(),
                request.getMessage(),
                request.getProviderResponse(),
                request.getCreatedAt(),
                request.getUpdatedAt()
        );
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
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

    public FoodCategory getFoodCategory() {
        return foodCategory;
    }

    public void setFoodCategory(FoodCategory foodCategory) {
        this.foodCategory = foodCategory;
    }

    public BigDecimal getDonationTotalQuantity() {
        return donationTotalQuantity;
    }

    public void setDonationTotalQuantity(BigDecimal donationTotalQuantity) {
        this.donationTotalQuantity = donationTotalQuantity;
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

    public DonationRequestStatus getStatus() {
        return status;
    }

    public void setStatus(DonationRequestStatus status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getProviderResponse() {
        return providerResponse;
    }

    public void setProviderResponse(String providerResponse) {
        this.providerResponse = providerResponse;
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
