package com.foodloop.backend.verification.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.verification.entity.CollectionVerification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Safe API response confirming successful QR-based collection verification.
 * Never exposes token hashes, raw tokens, user credentials, or internal persistence details.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CollectionVerificationResponse {

    private UUID verificationId;
    private UUID pickupId;
    private UUID donationRequestId;
    private UUID foodDonationId;
    private String donationTitle;
    private BigDecimal collectedQuantity;
    private QuantityUnit quantityUnit;
    private UUID providerOrganisationId;
    private String providerOrganisationName;
    private UUID ngoOrganisationId;
    private String ngoOrganisationName;
    private UUID verifiedByUserId;
    private PickupStatus pickupStatus;
    private LocalDateTime actualCollectedAt;
    private LocalDateTime verifiedAt;
    private String verificationMethod;
    private Boolean tokenConsumed;

    public CollectionVerificationResponse() {
    }

    public CollectionVerificationResponse(
            UUID verificationId,
            UUID pickupId,
            UUID donationRequestId,
            UUID foodDonationId,
            String donationTitle,
            BigDecimal collectedQuantity,
            QuantityUnit quantityUnit,
            UUID providerOrganisationId,
            String providerOrganisationName,
            UUID ngoOrganisationId,
            String ngoOrganisationName,
            UUID verifiedByUserId,
            PickupStatus pickupStatus,
            LocalDateTime actualCollectedAt,
            LocalDateTime verifiedAt,
            String verificationMethod,
            Boolean tokenConsumed
    ) {
        this.verificationId = verificationId;
        this.pickupId = pickupId;
        this.donationRequestId = donationRequestId;
        this.foodDonationId = foodDonationId;
        this.donationTitle = donationTitle;
        this.collectedQuantity = collectedQuantity;
        this.quantityUnit = quantityUnit;
        this.providerOrganisationId = providerOrganisationId;
        this.providerOrganisationName = providerOrganisationName;
        this.ngoOrganisationId = ngoOrganisationId;
        this.ngoOrganisationName = ngoOrganisationName;
        this.verifiedByUserId = verifiedByUserId;
        this.pickupStatus = pickupStatus;
        this.actualCollectedAt = actualCollectedAt;
        this.verifiedAt = verifiedAt;
        this.verificationMethod = verificationMethod;
        this.tokenConsumed = tokenConsumed;
    }

    public static CollectionVerificationResponse fromEntity(CollectionVerification verification) {
        if (verification == null) {
            return null;
        }

        Pickup pickup = verification.getPickup();
        DonationRequest request = pickup != null ? pickup.getDonationRequest() : null;
        FoodDonation donation = request != null ? request.getFoodDonation() : null;
        Organisation providerOrg = verification.getProviderOrganisation();
        Organisation ngoOrg = verification.getNgoOrganisation();
        User verifiedBy = verification.getVerifiedByUser();

        return new CollectionVerificationResponse(
                verification.getId(),
                pickup != null ? pickup.getId() : null,
                request != null ? request.getId() : null,
                donation != null ? donation.getId() : null,
                donation != null ? donation.getTitle() : null,
                request != null ? request.getRequestedQuantity() : null,
                request != null ? request.getQuantityUnit() : null,
                providerOrg != null ? providerOrg.getId() : null,
                providerOrg != null ? providerOrg.getName() : null,
                ngoOrg != null ? ngoOrg.getId() : null,
                ngoOrg != null ? ngoOrg.getName() : null,
                verifiedBy != null ? verifiedBy.getId() : null,
                pickup != null ? pickup.getStatus() : null,
                pickup != null ? pickup.getActualCollectedAt() : null,
                verification.getVerifiedAt(),
                verification.getVerificationMethod(),
                verification.getTokenConsumed()
        );
    }

    public UUID getVerificationId() {
        return verificationId;
    }

    public void setVerificationId(UUID verificationId) {
        this.verificationId = verificationId;
    }

    public UUID getPickupId() {
        return pickupId;
    }

    public void setPickupId(UUID pickupId) {
        this.pickupId = pickupId;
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

    public BigDecimal getCollectedQuantity() {
        return collectedQuantity;
    }

    public void setCollectedQuantity(BigDecimal collectedQuantity) {
        this.collectedQuantity = collectedQuantity;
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

    public UUID getVerifiedByUserId() {
        return verifiedByUserId;
    }

    public void setVerifiedByUserId(UUID verifiedByUserId) {
        this.verifiedByUserId = verifiedByUserId;
    }

    public PickupStatus getPickupStatus() {
        return pickupStatus;
    }

    public void setPickupStatus(PickupStatus pickupStatus) {
        this.pickupStatus = pickupStatus;
    }

    public LocalDateTime getActualCollectedAt() {
        return actualCollectedAt;
    }

    public void setActualCollectedAt(LocalDateTime actualCollectedAt) {
        this.actualCollectedAt = actualCollectedAt;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public String getVerificationMethod() {
        return verificationMethod;
    }

    public void setVerificationMethod(String verificationMethod) {
        this.verificationMethod = verificationMethod;
    }

    public Boolean getTokenConsumed() {
        return tokenConsumed;
    }

    public void setTokenConsumed(Boolean tokenConsumed) {
        this.tokenConsumed = tokenConsumed;
    }
}
