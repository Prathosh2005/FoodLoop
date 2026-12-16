package com.foodloop.backend.request.entity;

import com.foodloop.backend.common.base.BaseEntity;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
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
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Entity representing an NGO's request for a specific quantity of a surplus food donation.
 * Requests begin in PENDING status and can only transition once to APPROVED, REJECTED, or CANCELLED.
 */
@Entity
@Table(
        name = "donation_requests",
        indexes = {
                @Index(name = "idx_donation_requests_donation", columnList = "food_donation_id"),
                @Index(name = "idx_donation_requests_ngo_org", columnList = "ngo_organisation_id"),
                @Index(name = "idx_donation_requests_status", columnList = "status"),
                @Index(name = "idx_donation_requests_donation_status", columnList = "food_donation_id, status"),
                @Index(name = "idx_donation_requests_ngo_status", columnList = "ngo_organisation_id, status"),
                @Index(
                        name = "idx_donation_requests_donation_ngo_status",
                        columnList = "food_donation_id, ngo_organisation_id, status"
                )
        }
)
public class DonationRequest extends BaseEntity {

    /**
     * Unidirectional ManyToOne association to the target FoodDonation.
     * No cascade delete is configured to protect donation records.
     */
    @NotNull(message = "Food donation is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "food_donation_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_donation_requests_food_donation")
    )
    private FoodDonation foodDonation;

    /**
     * Unidirectional ManyToOne association to the requesting NGO Organisation.
     * No cascade delete is configured to protect organisation records.
     */
    @NotNull(message = "NGO organisation is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "ngo_organisation_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_donation_requests_ngo_organisation")
    )
    private Organisation ngoOrganisation;

    @NotNull(message = "Requested quantity is required")
    @Positive(message = "Requested quantity must be greater than zero")
    @Digits(integer = 8, fraction = 2, message = "Requested quantity must have at most 8 integer digits and 2 decimal places")
    @Column(name = "requested_quantity", nullable = false, precision = 10, scale = 2)
    private BigDecimal requestedQuantity;

    @NotNull(message = "Quantity unit is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "quantity_unit", nullable = false, length = 30)
    private QuantityUnit quantityUnit;

    @NotNull(message = "Request status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private DonationRequestStatus status;

    @Size(max = 500, message = "Message cannot exceed 500 characters")
    @Column(name = "message", length = 500)
    private String message;

    @Size(max = 500, message = "Provider response cannot exceed 500 characters")
    @Column(name = "provider_response", length = 500)
    private String providerResponse;

    @Version
    @Column(name = "version")
    private Long version;

    protected DonationRequest() {
        super();
        this.status = DonationRequestStatus.PENDING;
    }

    public DonationRequest(
            FoodDonation foodDonation,
            Organisation ngoOrganisation,
            BigDecimal requestedQuantity,
            QuantityUnit quantityUnit,
            DonationRequestStatus status,
            String message,
            String providerResponse
    ) {
        super();
        this.foodDonation = foodDonation;
        this.ngoOrganisation = ngoOrganisation;
        this.requestedQuantity = requestedQuantity;
        this.quantityUnit = quantityUnit;
        this.status = status != null ? status : DonationRequestStatus.PENDING;
        this.message = message;
        this.providerResponse = providerResponse;
    }

    /**
     * Transitions this request to a valid next status according to {@link DonationRequestStatus} rules.
     *
     * @param targetStatus desired next status
     * @throws IllegalArgumentException if targetStatus is null
     * @throws IllegalStateException    if the status transition is invalid
     */
    public void transitionStatus(DonationRequestStatus targetStatus) {
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target donation request status cannot be null");
        }
        if (!this.status.canTransitionTo(targetStatus)) {
            throw new IllegalStateException(
                    "Invalid donation request status transition from " + this.status + " to " + targetStatus
            );
        }
        this.status = targetStatus;
    }

    /**
     * Cancels an active (PENDING or APPROVED) donation request solely because its parent
     * {@link FoodDonation} was cancelled by the provider without active blocking pickups.
     * Preserves normal NGO/provider transition restrictions via {@link #transitionStatus}.
     *
     * @throws IllegalStateException if the request is already REJECTED or CANCELLED
     */
    public void cancelDueToDonationCancellation() {
        if (this.status != DonationRequestStatus.PENDING && this.status != DonationRequestStatus.APPROVED) {
            throw new IllegalStateException(
                    "Only active (PENDING or APPROVED) requests can be cancelled due to donation cancellation. Current status: "
                            + this.status
            );
        }
        this.status = DonationRequestStatus.CANCELLED;
    }

    public FoodDonation getFoodDonation() {
        return foodDonation;
    }

    public void setFoodDonation(FoodDonation foodDonation) {
        this.foodDonation = foodDonation;
    }

    public Organisation getNgoOrganisation() {
        return ngoOrganisation;
    }

    public void setNgoOrganisation(Organisation ngoOrganisation) {
        this.ngoOrganisation = ngoOrganisation;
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

    public Long getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return "DonationRequest{" +
                "id=" + getId() +
                ", foodDonationId=" + (foodDonation != null ? foodDonation.getId() : "none") +
                ", ngoOrganisationId=" + (ngoOrganisation != null ? ngoOrganisation.getId() : "none") +
                ", requestedQuantity=" + requestedQuantity +
                ", quantityUnit=" + quantityUnit +
                ", status=" + status +
                '}';
    }
}
