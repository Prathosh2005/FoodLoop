package com.foodloop.backend.request.dto;

import com.foodloop.backend.donation.entity.QuantityUnit;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request DTO for an NGO submitting a request against an available food donation.
 * NGO identity is derived strictly from the authenticated principal.
 */
public class CreateDonationRequest {

    @NotNull(message = "Requested quantity is required")
    @DecimalMin(value = "0.01", inclusive = true, message = "Requested quantity must be greater than zero")
    @Digits(integer = 8, fraction = 2, message = "Requested quantity must have at most 8 integer digits and 2 decimal places")
    private BigDecimal requestedQuantity;

    /**
     * Optional unit; when supplied, it must match the target donation's quantity unit.
     */
    private QuantityUnit quantityUnit;

    @Size(max = 500, message = "Message cannot exceed 500 characters")
    private String message;

    public CreateDonationRequest() {
    }

    public CreateDonationRequest(BigDecimal requestedQuantity, QuantityUnit quantityUnit, String message) {
        this.requestedQuantity = requestedQuantity;
        this.quantityUnit = quantityUnit;
        this.message = message;
    }

    public CreateDonationRequest(BigDecimal requestedQuantity, String message) {
        this(requestedQuantity, null, message);
    }

    public BigDecimal getRequestedQuantity() {
        return requestedQuantity;
    }

    public void setRequestedQuantity(BigDecimal requestedQuantity) {
        this.requestedQuantity = requestedQuantity;
    }

    public QuantityUnit getQuantityUnit() {
        return quantityUnit;
    }

    public void setQuantityUnit(QuantityUnit quantityUnit) {
        this.quantityUnit = quantityUnit;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
