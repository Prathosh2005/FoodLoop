package com.foodloop.backend.verification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request DTO submitted by an authorised NGO user when scanning a provider's QR verification token.
 */
public class VerifyCollectionRequest {

    @NotBlank(message = "Verification token is required")
    @Size(max = 512, message = "Verification token cannot exceed 512 characters")
    private String verificationToken;

    public VerifyCollectionRequest() {
    }

    public VerifyCollectionRequest(String verificationToken) {
        this.verificationToken = verificationToken;
    }

    public String getVerificationToken() {
        return verificationToken;
    }

    public void setVerificationToken(String verificationToken) {
        this.verificationToken = verificationToken;
    }

    @Override
    public String toString() {
        return "VerifyCollectionRequest{verificationToken='[REDACTED]'}";
    }
}
