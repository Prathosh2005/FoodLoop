package com.foodloop.backend.pickup.entity;

import com.foodloop.backend.common.base.BaseEntity;
import com.foodloop.backend.request.entity.DonationRequest;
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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Entity representing a scheduled food collection pickup associated with an approved {@link DonationRequest}.
 * Supports in-place NGO rescheduling and replacement pickups after CANCELLED or FAILED outcomes.
 * Completion timestamps ({@code actualCollectedAt}) are reserved for Module 6 QR verification.
 */
@Entity
@Table(
        name = "pickups",
        indexes = {
                @Index(name = "idx_pickups_donation_request", columnList = "donation_request_id"),
                @Index(name = "idx_pickups_status", columnList = "status"),
                @Index(name = "idx_pickups_scheduled_at", columnList = "scheduled_pickup_at"),
                @Index(name = "idx_pickups_request_status", columnList = "donation_request_id, status")
        }
)
public class Pickup extends BaseEntity {

    /**
     * Unidirectional ManyToOne association to the parent DonationRequest.
     * No cascade delete is configured to protect request records.
     */
    @NotNull(message = "Donation request is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "donation_request_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_pickups_donation_request")
    )
    private DonationRequest donationRequest;

    @NotNull(message = "Scheduled pickup time is required")
    @Column(name = "scheduled_pickup_at", nullable = false)
    private LocalDateTime scheduledPickupAt;

    @NotBlank(message = "Collection address is required")
    @Size(max = 500, message = "Collection address cannot exceed 500 characters")
    @Column(name = "collection_address", nullable = false, length = 500)
    private String collectionAddress;

    @Size(max = 500, message = "Pickup instructions cannot exceed 500 characters")
    @Column(name = "pickup_instructions", length = 500)
    private String pickupInstructions;

    @NotNull(message = "Pickup status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PickupStatus status;

    /**
     * Reserved for Module 6 QR-based collection verification. Must remain null during Module 5.
     */
    @Column(name = "actual_collected_at")
    private LocalDateTime actualCollectedAt;

    @Size(max = 500, message = "Status reason cannot exceed 500 characters")
    @Column(name = "status_reason", length = 500)
    private String statusReason;

    @Version
    @Column(name = "version")
    private Long version;

    protected Pickup() {
        super();
        this.status = PickupStatus.SCHEDULED;
    }

    /**
     * Creates a new pickup in {@link PickupStatus#SCHEDULED} state.
     */
    public Pickup(
            DonationRequest donationRequest,
            LocalDateTime scheduledPickupAt,
            String collectionAddress,
            String pickupInstructions
    ) {
        this(donationRequest, scheduledPickupAt, collectionAddress, pickupInstructions, PickupStatus.SCHEDULED, null);
    }

    /**
     * Creates a new pickup, enforcing that every newly created pickup starts in {@link PickupStatus#SCHEDULED}.
     * Callers cannot construct a pickup directly in {@link PickupStatus#COMPLETED} or any other non-initial state.
     */
    public Pickup(
            DonationRequest donationRequest,
            LocalDateTime scheduledPickupAt,
            String collectionAddress,
            String pickupInstructions,
            PickupStatus status,
            String statusReason
    ) {
        super();
        if (status != null && status != PickupStatus.SCHEDULED) {
            throw new IllegalArgumentException(
                    "New pickups must begin in SCHEDULED status. Provided: " + status
            );
        }
        this.donationRequest = donationRequest;
        this.scheduledPickupAt = scheduledPickupAt;
        this.collectionAddress = collectionAddress;
        this.pickupInstructions = pickupInstructions;
        this.status = PickupStatus.SCHEDULED;
        this.statusReason = statusReason;
    }

    /**
     * Transitions this pickup to a valid next non-completion status according to {@link PickupStatus} rules.
     * Transition to {@link PickupStatus#COMPLETED} must occur exclusively via {@link #markCompleted(LocalDateTime)}.
     *
     * @param targetStatus desired next status
     * @throws IllegalArgumentException if targetStatus is null
     * @throws IllegalStateException    if the transition is not permitted or attempts direct COMPLETED
     */
    public void transitionStatus(PickupStatus targetStatus) {
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target pickup status cannot be null");
        }
        if (targetStatus == PickupStatus.COMPLETED) {
            throw new IllegalStateException(
                    "Pickup completion is permitted only via markCompleted(collectedAt) during QR verification"
            );
        }
        if (!this.status.canTransitionTo(targetStatus)) {
            throw new IllegalStateException(
                    "Invalid pickup status transition from " + this.status + " to " + targetStatus
            );
        }
        this.status = targetStatus;
    }

    /**
     * Atomically completes an {@link PickupStatus#IN_PROGRESS} pickup during QR collection verification
     * and records {@code actualCollectedAt} once.
     *
     * @param collectedAt actual collection timestamp
     */
    public void markCompleted(LocalDateTime collectedAt) {
        if (collectedAt == null) {
            throw new IllegalArgumentException("Actual collection timestamp cannot be null");
        }
        if (!this.status.canTransitionTo(PickupStatus.COMPLETED)) {
            throw new IllegalStateException(
                    "Invalid pickup status transition from " + this.status + " to " + PickupStatus.COMPLETED
            );
        }
        if (this.actualCollectedAt != null) {
            throw new IllegalStateException("Actual collection timestamp has already been recorded");
        }
        this.status = PickupStatus.COMPLETED;
        this.actualCollectedAt = collectedAt;
    }

    public DonationRequest getDonationRequest() {
        return donationRequest;
    }

    public void setDonationRequest(DonationRequest donationRequest) {
        this.donationRequest = donationRequest;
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

    public LocalDateTime getActualCollectedAt() {
        return actualCollectedAt;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public void setStatusReason(String statusReason) {
        this.statusReason = statusReason;
    }

    public Long getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return "Pickup{" +
                "id=" + getId() +
                ", donationRequestId=" + (donationRequest != null ? donationRequest.getId() : "none") +
                ", scheduledPickupAt=" + scheduledPickupAt +
                ", status=" + status +
                '}';
    }
}
