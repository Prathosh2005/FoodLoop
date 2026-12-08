package com.foodloop.backend.request.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional request body DTO when a provider rejects a pending donation request.
 */
public class RejectDonationRequest {

    @Size(max = 500, message = "Provider response cannot exceed 500 characters")
    private String providerResponse;

    public RejectDonationRequest() {
    }

    public RejectDonationRequest(String providerResponse) {
        this.providerResponse = providerResponse;
    }

    public String getProviderResponse() {
        return providerResponse;
    }

    public void setProviderResponse(String providerResponse) {
        this.providerResponse = providerResponse;
    }
}
