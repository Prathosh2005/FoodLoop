package com.foodloop.backend.organization.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Summary DTO representing an organisation in PLATFORM_ADMIN paginated verification listings.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AdminOrganisationSummaryResponse {

    private UUID id;
    private String name;
    private OrganisationType type;
    private String email;
    private String registrationNumber;
    private OrganisationVerificationStatus verificationStatus;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public AdminOrganisationSummaryResponse() {
    }

    public AdminOrganisationSummaryResponse(
            UUID id,
            String name,
            OrganisationType type,
            String email,
            String registrationNumber,
            OrganisationVerificationStatus verificationStatus,
            LocalDateTime reviewedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.email = email;
        this.registrationNumber = registrationNumber;
        this.verificationStatus = verificationStatus;
        this.reviewedAt = reviewedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static AdminOrganisationSummaryResponse fromEntity(Organisation organisation) {
        if (organisation == null) {
            return null;
        }
        return new AdminOrganisationSummaryResponse(
                organisation.getId(),
                organisation.getName(),
                organisation.getType(),
                organisation.getEmail(),
                organisation.getRegistrationNumber(),
                organisation.getVerificationStatus(),
                organisation.getReviewedAt(),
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

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
