package com.foodloop.backend.verification.entity;

import com.foodloop.backend.common.base.BaseEntity;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.user.entity.User;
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
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Stores only the SHA-256 hash of a one-time QR verification token associated with a single {@link Pickup}.
 * Raw tokens are never persisted. Regenerating a token marks prior active tokens as {@code REPLACED},
 * and successful verification atomically marks the token {@code CONSUMED}.
 */
@Entity
@Table(
        name = "pickup_verification_tokens",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_pickup_verification_tokens_hash", columnNames = "token_hash")
        },
        indexes = {
                @Index(name = "idx_pvt_pickup", columnList = "pickup_id"),
                @Index(name = "idx_pvt_pickup_status", columnList = "pickup_id, status"),
                @Index(name = "idx_pvt_expires_at", columnList = "expires_at")
        }
)
public class PickupVerificationToken extends BaseEntity {

    @NotNull(message = "Pickup is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "pickup_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_pickup_verification_tokens_pickup")
    )
    private Pickup pickup;

    @NotNull(message = "Issuing user is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "issued_by_user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_pickup_verification_tokens_issued_by_user")
    )
    private User issuedByUser;

    @NotBlank(message = "Token hash is required")
    @Size(min = 64, max = 64, message = "Token hash must be a 64-character SHA-256 hex digest")
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @NotNull(message = "Token expiry timestamp is required")
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @NotNull(message = "Token status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PickupVerificationTokenStatus status;

    @Column(name = "replaced_at")
    private LocalDateTime replacedAt;

    @Column(name = "consumed_at")
    private LocalDateTime consumedAt;

    @Version
    @Column(name = "version")
    private Long version;

    protected PickupVerificationToken() {
        super();
        this.status = PickupVerificationTokenStatus.ACTIVE;
    }

    public PickupVerificationToken(
            Pickup pickup,
            User issuedByUser,
            String tokenHash,
            LocalDateTime expiresAt
    ) {
        super();
        this.pickup = pickup;
        this.issuedByUser = issuedByUser;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.status = PickupVerificationTokenStatus.ACTIVE;
    }

    /**
     * Marks an active token as replaced when a provider regenerates a new token.
     */
    public void markReplaced(LocalDateTime timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("Replacement timestamp cannot be null");
        }
        if (this.status != PickupVerificationTokenStatus.ACTIVE) {
            throw new IllegalStateException("Only ACTIVE tokens can be marked as REPLACED");
        }
        this.status = PickupVerificationTokenStatus.REPLACED;
        this.replacedAt = timestamp;
    }

    /**
     * Atomically marks an active token as consumed upon successful collection verification.
     */
    public void markConsumed(LocalDateTime timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("Consumption timestamp cannot be null");
        }
        if (this.status != PickupVerificationTokenStatus.ACTIVE) {
            throw new IllegalStateException("Only ACTIVE tokens can be consumed");
        }
        this.status = PickupVerificationTokenStatus.CONSUMED;
        this.consumedAt = timestamp;
    }

    public Pickup getPickup() {
        return pickup;
    }

    public User getIssuedByUser() {
        return issuedByUser;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public PickupVerificationTokenStatus getStatus() {
        return status;
    }

    public LocalDateTime getReplacedAt() {
        return replacedAt;
    }

    public LocalDateTime getConsumedAt() {
        return consumedAt;
    }

    public Long getVersion() {
        return version;
    }
}
