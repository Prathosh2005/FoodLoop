package com.foodloop.backend.pickup.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request DTO requiring a reason when cancelling or marking a pickup as failed.
 */
public class PickupStatusReasonRequest {

    @NotBlank(message = "Reason is required")
    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;

    public PickupStatusReasonRequest() {
    }

    public PickupStatusReasonRequest(String reason) {
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
