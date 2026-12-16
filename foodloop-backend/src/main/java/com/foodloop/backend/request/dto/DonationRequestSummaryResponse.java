package com.foodloop.backend.request.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Compact summary DTO used for paginated lists of donation requests.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DonationRequestSummaryResponse {

    private UUID id;
    private UUID foodDonationId;
    private String donationTitle;
    private UUID ngoOrganisationId;
    private String ngoOrganisationName;
    private BigDecimal requestedQuantity;
    private QuantityUnit quantityUnit;
    private DonationRequestStatus status;
    private String message;
    private String providerResponse;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public DonationRequestSummaryResponse() {
    }

    public DonationRequestSummaryResponse(
            UUID id,
            UUID foodDonationId,
            String donationTitle,
            UUID ngoOrganisationId,
            String ngoOrganisationName,
            BigDecimal requestedQuantity,
            QuantityUnit quantityUnit,
            DonationRequestStatus status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this(
                id,
                foodDonationId,
                donationTitle,
                ngoOrganisationId,
                ngoOrganisationName,
                requestedQuantity,
                quantityUnit,
                status,
                null,
                null,
                createdAt,
                updatedAt
        );
    }

    public DonationRequestSummaryResponse(
            UUID id,
            UUID foodDonationId,
            String donationTitle,
            UUID ngoOrganisationId,
            String ngoOrganisationName,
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
        this.ngoOrganisationId = ngoOrganisationId;
        this.ngoOrganisationName = ngoOrganisationName;
        this.requestedQuantity = requestedQuantity;
        this.quantityUnit = quantityUnit;
        this.status = status;
        this.message = message;
        this.providerResponse = providerResponse;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static DonationRequestSummaryResponse fromEntity(DonationRequest request) {
        if (request == null) {
            return null;
        }

        UUID donationId = null;
        String title = null;
        FoodDonation donation = request.getFoodDonation();
        if (donation != null) {
            donationId = donation.getId();
            title = donation.getTitle();
        }

        UUID ngoId = null;
        String ngoName = null;
        Organisation ngo = request.getNgoOrganisation();
        if (ngo != null) {
            ngoId = ngo.getId();
            ngoName = ngo.getName();
        }

        return new DonationRequestSummaryResponse(
                request.getId(),
                donationId,
                title,
                ngoId,
                ngoName,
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
