package com.foodloop.backend.organization.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.user.entity.User;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Detailed administrative DTO representing an organisation and its verification review audit metadata
 * for PLATFORM_ADMIN users.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AdminOrganisationDetailResponse {

    private UUID id;
    private String name;
    private OrganisationType type;
    private String email;
    private String registrationNumber;
    private OrganisationVerificationStatus verificationStatus;
    private String description;
    private String phoneNumber;
    private String address;
    private LocalDateTime verifiedAt;
    private LocalDateTime reviewedAt;
    private String reviewReason;
    private UUID reviewedByUserId;
    private String reviewedByName;
    private String reviewedByEmail;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public AdminOrganisationDetailResponse() {
    }

    public AdminOrganisationDetailResponse(
            UUID id,
            String name,
            OrganisationType type,
            String email,
            String registrationNumber,
            OrganisationVerificationStatus verificationStatus,
            String description,
            String phoneNumber,
            String address,
            LocalDateTime verifiedAt,
            LocalDateTime reviewedAt,
            String reviewReason,
            UUID reviewedByUserId,
            String reviewedByName,
            String reviewedByEmail,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.email = email;
        this.registrationNumber = registrationNumber;
        this.verificationStatus = verificationStatus;
        this.description = description;
        this.phoneNumber = phoneNumber;
        this.address = address;
        this.verifiedAt = verifiedAt;
        this.reviewedAt = reviewedAt;
        this.reviewReason = reviewReason;
        this.reviewedByUserId = reviewedByUserId;
        this.reviewedByName = reviewedByName;
        this.reviewedByEmail = reviewedByEmail;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static AdminOrganisationDetailResponse fromEntity(Organisation organisation) {
        if (organisation == null) {
            return null;
        }
        User reviewer = organisation.getReviewedBy();
        UUID reviewerId = reviewer != null ? reviewer.getId() : null;
        String reviewerName = reviewer != null ? reviewer.getFullName() : null;
        String reviewerEmail = reviewer != null ? reviewer.getEmail() : null;

        return new AdminOrganisationDetailResponse(
                organisation.getId(),
                organisation.getName(),
                organisation.getType(),
                organisation.getEmail(),
                organisation.getRegistrationNumber(),
                organisation.getVerificationStatus(),
                organisation.getDescription(),
                organisation.getPhoneNumber(),
                organisation.getAddress(),
                organisation.getVerifiedAt(),
                organisation.getReviewedAt(),
                organisation.getReviewReason(),
                reviewerId,
                reviewerName,
                reviewerEmail,
                organisation.getCreatedAt(),
                organisation.getUpdatedAt()
        );
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public OrganisationType getType() {
        return type;
    }

    public String getEmail() {
        return email;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public OrganisationVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getDescription() {
        return description;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getAddress() {
        return address;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewReason() {
        return reviewReason;
    }

    public UUID getReviewedByUserId() {
        return reviewedByUserId;
    }

    public String getReviewedByName() {
        return reviewedByName;
    }

    public String getReviewedByEmail() {
        return reviewedByEmail;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
