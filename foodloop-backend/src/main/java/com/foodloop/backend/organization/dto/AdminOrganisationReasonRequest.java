package com.foodloop.backend.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request DTO used by PLATFORM_ADMIN when rejecting a PENDING organisation.
 */
public class AdminOrganisationReasonRequest {

    @NotBlank(message = "Rejection reason is required")
    @Size(max = 500, message = "Rejection reason cannot exceed 500 characters")
    private String reason;

    public AdminOrganisationReasonRequest() {
    }

    public AdminOrganisationReasonRequest(String reason) {
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
