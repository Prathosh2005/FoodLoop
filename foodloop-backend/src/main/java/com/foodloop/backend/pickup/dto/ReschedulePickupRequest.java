package com.foodloop.backend.pickup.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Request DTO for an NGO rescheduling a CONFIRMED pickup back to SCHEDULED.
 */
public class ReschedulePickupRequest {

    @NotNull(message = "New scheduled pickup time is required")
    private LocalDateTime scheduledPickupAt;

    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;

    public ReschedulePickupRequest() {
    }

    public ReschedulePickupRequest(LocalDateTime scheduledPickupAt, String reason) {
        this.scheduledPickupAt = scheduledPickupAt;
        this.reason = reason;
    }

    public LocalDateTime getScheduledPickupAt() {
        return scheduledPickupAt;
    }

    public void setScheduledPickupAt(LocalDateTime scheduledPickupAt) {
        this.scheduledPickupAt = scheduledPickupAt;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
