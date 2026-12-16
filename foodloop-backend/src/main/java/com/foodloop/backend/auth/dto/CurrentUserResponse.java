package com.foodloop.backend.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.organization.dto.OrganisationResponse;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.user.dto.UserResponse;

/**
 * Data Transfer Object returned by {@code GET /api/auth/me} containing fresh user
 * and organisation state from PostgreSQL without issuing a new JWT.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CurrentUserResponse {

    private UserResponse user;
    private OrganisationResponse organisation;
    private OrganisationVerificationStatus organisationVerificationStatus;
    private String reviewReason;

    public CurrentUserResponse() {
    }

    public CurrentUserResponse(UserResponse user, OrganisationResponse organisation) {
        this(user, organisation, null);
    }

    public CurrentUserResponse(UserResponse user, OrganisationResponse organisation, String reviewReason) {
        this.user = user;
        this.organisation = organisation;
        if (organisation != null) {
            this.organisationVerificationStatus = organisation.getVerificationStatus();
        }
        this.reviewReason = reviewReason;
    }

    public UserResponse getUser() {
        return user;
    }

    public void setUser(UserResponse user) {
        this.user = user;
    }

    public OrganisationResponse getOrganisation() {
        return organisation;
    }

    public void setOrganisation(OrganisationResponse organisation) {
        this.organisation = organisation;
        this.organisationVerificationStatus = organisation != null
                ? organisation.getVerificationStatus()
                : null;
    }

    public OrganisationVerificationStatus getOrganisationVerificationStatus() {
        return organisationVerificationStatus;
    }

    public void setOrganisationVerificationStatus(OrganisationVerificationStatus organisationVerificationStatus) {
        this.organisationVerificationStatus = organisationVerificationStatus;
    }

    public String getReviewReason() {
        return reviewReason;
    }

    public void setReviewReason(String reviewReason) {
        this.reviewReason = reviewReason;
    }
}
