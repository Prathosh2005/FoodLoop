package com.foodloop.backend.donation.dto;

import com.foodloop.backend.donation.entity.DonationStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Request DTO for transitioning a food donation's lifecycle status.
 */
public class UpdateDonationStatusRequest {

    @NotNull(message = "Target donation status is required")
    private DonationStatus status;

    public UpdateDonationStatusRequest() {
    }

    public UpdateDonationStatusRequest(DonationStatus status) {
        this.status = status;
    }

    public DonationStatus getStatus() {
        return status;
    }

    public void setStatus(DonationStatus status) {
        this.status = status;
    }
}
