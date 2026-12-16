package com.foodloop.backend.pickup.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Request DTO for an NGO scheduling a pickup for an approved donation request.
 */
public class SchedulePickupRequest {

    @NotNull(message = "Scheduled pickup time is required")
    private LocalDateTime scheduledPickupAt;

    @NotBlank(message = "Collection address is required")
    @Size(max = 500, message = "Collection address cannot exceed 500 characters")
    private String collectionAddress;

    @Size(max = 500, message = "Pickup instructions cannot exceed 500 characters")
    private String pickupInstructions;

    public SchedulePickupRequest() {
    }

    public SchedulePickupRequest(
            LocalDateTime scheduledPickupAt,
            String collectionAddress,
            String pickupInstructions
    ) {
        this.scheduledPickupAt = scheduledPickupAt;
        this.collectionAddress = collectionAddress;
        this.pickupInstructions = pickupInstructions;
    }

    public LocalDateTime getScheduledPickupAt() {
        return scheduledPickupAt;
    }

    public void setScheduledPickupAt(LocalDateTime scheduledPickupAt) {
        this.scheduledPickupAt = scheduledPickupAt;
    }

    public String getCollectionAddress() {
        return collectionAddress;
    }

    public void setCollectionAddress(String collectionAddress) {
        this.collectionAddress = collectionAddress;
    }

    public String getPickupInstructions() {
        return pickupInstructions;
    }

    public void setPickupInstructions(String pickupInstructions) {
        this.pickupInstructions = pickupInstructions;
    }
}
