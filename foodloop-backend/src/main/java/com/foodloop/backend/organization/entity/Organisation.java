package com.foodloop.backend.organization.entity;

import com.foodloop.backend.common.base.BaseEntity;
import com.foodloop.backend.organization.exception.InvalidOrganisationOperationException;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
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
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Entity representing an organization on FoodLoop (either a food PROVIDER or an NGO).
 * An organization can have multiple registered user accounts.
 */
@Entity
@Table(
        name = "organisations",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_organisations_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_organisations_reg_num", columnNames = "registration_number")
        },
        indexes = {
                @Index(name = "idx_organisations_verification_status", columnList = "verification_status"),
                @Index(
                        name = "idx_organisations_status_type_created",
                        columnList = "verification_status, type, created_at"
                )
        }
)
public class Organisation extends BaseEntity {

    @NotBlank(message = "Organisation name is required")
    @Size(min = 2, max = 255, message = "Organisation name must be between 2 and 255 characters")
    @Column(name = "name", nullable = false)
    private String name;

    @NotNull(message = "Organisation type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 50)
    private OrganisationType type;

    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    @Column(name = "description", length = 1000)
    private String description;

    @NotBlank(message = "Official email is required")
    @Email(message = "Invalid email format")
    @Size(max = 255, message = "Email cannot exceed 255 characters")
    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Size(max = 50, message = "Phone number cannot exceed 50 characters")
    @Column(name = "phone_number", length = 50)
    private String phoneNumber;

    @NotBlank(message = "Registration number is required")
    @Size(max = 100, message = "Registration number cannot exceed 100 characters")
    @Column(name = "registration_number", nullable = false, length = 100)
    private String registrationNumber;

    @Size(max = 500, message = "Address cannot exceed 500 characters")
    @Column(name = "address", length = 500)
    private String address;

    @NotNull(message = "Verification status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 50)
    private OrganisationVerificationStatus verificationStatus;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "reviewed_by_user_id",
            nullable = true,
            foreignKey = @ForeignKey(name = "fk_organisations_reviewed_by_user")
    )
    private User reviewedBy;

    @Size(max = 500, message = "Review reason cannot exceed 500 characters")
    @Column(name = "review_reason", length = 500)
    private String reviewReason;

    @Version
    @Column(name = "version")
    private Long version;

    protected Organisation() {
        super();
        this.verificationStatus = OrganisationVerificationStatus.PENDING;
    }

    public Organisation(
            String name,
            OrganisationType type,
            String description,
            String email,
            String phoneNumber,
            String registrationNumber,
            String address,
            OrganisationVerificationStatus verificationStatus
    ) {
        super();
        this.name = name;
        this.type = type;
        this.description = description;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.registrationNumber = registrationNumber;
        this.address = address;
        this.verificationStatus = verificationStatus != null ? verificationStatus : OrganisationVerificationStatus.PENDING;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public OrganisationType getType() {
        return type;
    }

    public void setType(OrganisationType type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public OrganisationVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public User getReviewedBy() {
        return reviewedBy;
    }

    public String getReviewReason() {
        return reviewReason;
    }

    public Long getVersion() {
        return version;
    }

    /**
     * Applies an authoritative administrative verification decision from PENDING to
     * either VERIFIED or REJECTED. Never modifies organisation identity, type, or
     * registration number.
     */
    public void applyVerificationDecision(
            OrganisationVerificationStatus targetStatus,
            User reviewer,
            String reasonOrNote,
            LocalDateTime decisionTimestamp
    ) {
        if (targetStatus != OrganisationVerificationStatus.VERIFIED
                && targetStatus != OrganisationVerificationStatus.REJECTED) {
            throw new InvalidOrganisationOperationException(
                    "Administrative verification target status must be VERIFIED or REJECTED"
            );
        }

        if (this.verificationStatus != OrganisationVerificationStatus.PENDING) {
            throw new InvalidOrganisationOperationException(
                    "Only PENDING organisations can be verified or rejected. Current status: " + this.verificationStatus
            );
        }

        if (reviewer == null
                || reviewer.getId() == null
                || reviewer.getRole() != UserRole.PLATFORM_ADMIN
                || reviewer.getStatus() != UserStatus.ACTIVE
                || reviewer.getOrganization() != null) {
            throw new InvalidOrganisationOperationException(
                    "Verification decision requires an active PLATFORM_ADMIN reviewer without an organisation"
            );
        }

        if (decisionTimestamp == null) {
            throw new InvalidOrganisationOperationException("Decision timestamp is required");
        }

        String normalizedReason = reasonOrNote != null ? reasonOrNote.trim() : null;
        if (normalizedReason != null && normalizedReason.isEmpty()) {
            normalizedReason = null;
        }

        if (normalizedReason != null && normalizedReason.length() > 500) {
            throw new InvalidOrganisationOperationException("Review reason cannot exceed 500 characters");
        }

        if (targetStatus == OrganisationVerificationStatus.REJECTED && normalizedReason == null) {
            throw new InvalidOrganisationOperationException("Rejection reason is required");
        }

        this.verificationStatus = targetStatus;
        this.reviewedAt = decisionTimestamp;
        this.reviewedBy = reviewer;
        this.reviewReason = normalizedReason;
        if (targetStatus == OrganisationVerificationStatus.VERIFIED) {
            this.verifiedAt = decisionTimestamp;
        }
    }

    public boolean isVerified() {
        return this.verificationStatus == OrganisationVerificationStatus.VERIFIED;
    }

    public boolean canParticipateInOperations() {
        return this.verificationStatus != null && this.verificationStatus.canParticipateInOperations();
    }

    @Override
    public String toString() {
        return "Organisation{" +
                "id=" + getId() +
                ", name='" + name + '\'' +
                ", type=" + type +
                ", email='" + email + '\'' +
                ", registrationNumber='" + registrationNumber + '\'' +
                ", verificationStatus=" + verificationStatus +
                '}';
    }
}
