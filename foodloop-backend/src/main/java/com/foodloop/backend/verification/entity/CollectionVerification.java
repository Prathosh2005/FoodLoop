package com.foodloop.backend.verification.entity;

import com.foodloop.backend.common.base.BaseEntity;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Permanent audit record created exclusively when an NGO user successfully verifies
 * surplus food collection via a one-time QR token.
 * Enforces at most one verification record per {@link Pickup} and preserves records without cascade deletion.
 */
@Entity
@Table(
        name = "collection_verifications",
        indexes = {
                @Index(name = "idx_cv_verified_by_user", columnList = "verified_by_user_id"),
                @Index(name = "idx_cv_ngo_org", columnList = "ngo_organisation_id"),
                @Index(name = "idx_cv_provider_org", columnList = "provider_organisation_id"),
                @Index(name = "idx_cv_verified_at", columnList = "verified_at")
        }
)
public class CollectionVerification extends BaseEntity {

    public static final String METHOD_QR_TOKEN = "QR_TOKEN";

    @NotNull(message = "Pickup is required")
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "pickup_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_collection_verifications_pickup")
    )
    private Pickup pickup;

    @NotNull(message = "Verification token is required")
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "verification_token_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_collection_verifications_token")
    )
    private PickupVerificationToken verificationToken;

    @NotNull(message = "Verifying user is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "verified_by_user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_collection_verifications_verified_by_user")
    )
    private User verifiedByUser;

    @NotNull(message = "NGO organisation is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "ngo_organisation_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_collection_verifications_ngo_org")
    )
    private Organisation ngoOrganisation;

    @NotNull(message = "Provider organisation is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "provider_organisation_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_collection_verifications_provider_org")
    )
    private Organisation providerOrganisation;

    @NotNull(message = "Verification timestamp is required")
    @Column(name = "verified_at", nullable = false)
    private LocalDateTime verifiedAt;

    @NotBlank(message = "Verification method is required")
    @Size(max = 40, message = "Verification method cannot exceed 40 characters")
    @Column(name = "verification_method", nullable = false, length = 40)
    private String verificationMethod;

    @NotNull(message = "Token consumption state is required")
    @Column(name = "token_consumed", nullable = false)
    private Boolean tokenConsumed;

    @Version
    @Column(name = "version")
    private Long version;

    protected CollectionVerification() {
        super();
        this.verificationMethod = METHOD_QR_TOKEN;
        this.tokenConsumed = Boolean.TRUE;
    }

    public CollectionVerification(
            Pickup pickup,
            PickupVerificationToken verificationToken,
            User verifiedByUser,
            Organisation ngoOrganisation,
            Organisation providerOrganisation,
            LocalDateTime verifiedAt
    ) {
        super();
        this.pickup = pickup;
        this.verificationToken = verificationToken;
        this.verifiedByUser = verifiedByUser;
        this.ngoOrganisation = ngoOrganisation;
        this.providerOrganisation = providerOrganisation;
        this.verifiedAt = verifiedAt;
        this.verificationMethod = METHOD_QR_TOKEN;
        this.tokenConsumed = Boolean.TRUE;
    }

    public Pickup getPickup() {
        return pickup;
    }

    public PickupVerificationToken getVerificationToken() {
        return verificationToken;
    }

    public User getVerifiedByUser() {
        return verifiedByUser;
    }

    public Organisation getNgoOrganisation() {
        return ngoOrganisation;
    }

    public Organisation getProviderOrganisation() {
        return providerOrganisation;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public String getVerificationMethod() {
        return verificationMethod;
    }

    public Boolean getTokenConsumed() {
        return tokenConsumed;
    }

    public Long getVersion() {
        return version;
    }
}
