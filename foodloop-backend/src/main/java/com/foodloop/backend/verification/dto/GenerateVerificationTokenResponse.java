package com.foodloop.backend.verification.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.pickup.entity.PickupStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Response returned exactly once when a verified provider generates a one-time QR verification token.
 * Never exposes internal token hashes or JPA entities, and masks the raw token in {@link #toString()}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GenerateVerificationTokenResponse {

    private UUID pickupId;
    private String verificationToken;
    private LocalDateTime expiresAt;
    private long expirationMinutes;
    private PickupStatus pickupStatus;

    public GenerateVerificationTokenResponse() {
    }

    public GenerateVerificationTokenResponse(
            UUID pickupId,
            String verificationToken,
            LocalDateTime expiresAt,
            long expirationMinutes,
            PickupStatus pickupStatus
    ) {
        this.pickupId = pickupId;
        this.verificationToken = verificationToken;
        this.expiresAt = expiresAt;
        this.expirationMinutes = expirationMinutes;
        this.pickupStatus = pickupStatus;
    }

    public UUID getPickupId() {
        return pickupId;
    }

    public void setPickupId(UUID pickupId) {
        this.pickupId = pickupId;
    }

    public String getVerificationToken() {
        return verificationToken;
    }

    public void setVerificationToken(String verificationToken) {
        this.verificationToken = verificationToken;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public long getExpirationMinutes() {
        return expirationMinutes;
    }

    public void setExpirationMinutes(long expirationMinutes) {
        this.expirationMinutes = expirationMinutes;
    }

    public PickupStatus getPickupStatus() {
        return pickupStatus;
    }

    public void setPickupStatus(PickupStatus pickupStatus) {
        this.pickupStatus = pickupStatus;
    }

    @Override
    public String toString() {
        return "GenerateVerificationTokenResponse{" +
                "pickupId=" + pickupId +
                ", verificationToken='[REDACTED]'" +
                ", expiresAt=" + expiresAt +
                ", expirationMinutes=" + expirationMinutes +
                ", pickupStatus=" + pickupStatus +
                '}';
    }
}
