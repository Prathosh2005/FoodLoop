package com.foodloop.backend.pickup.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.pickup.dto.PickupSummaryResponse;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.service.PickupService;
import com.foodloop.backend.verification.dto.GenerateVerificationTokenResponse;
import com.foodloop.backend.verification.service.CollectionVerificationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller exposing pickup listing and QR verification token generation endpoints for verified PROVIDERs.
 */
@RestController
@RequestMapping("/api/provider")
public class ProviderPickupController {

    private final PickupService pickupService;
    private final CollectionVerificationService collectionVerificationService;

    public ProviderPickupController(
            PickupService pickupService,
            CollectionVerificationService collectionVerificationService
    ) {
        this.pickupService = pickupService;
        this.collectionVerificationService = collectionVerificationService;
    }

    /**
     * List paginated pickups belonging to donations owned by the authenticated provider.
     */
    @GetMapping("/pickups/my")
    public ResponseEntity<ApiResponse<PagedResponse<PickupSummaryResponse>>> getMyPickups(
            @RequestParam(required = false) PickupStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PagedResponse<PickupSummaryResponse> response = pickupService.getMyProviderPickups(status, page, size);
        return ResponseEntity.ok(ApiResponse.success("Provider pickups retrieved successfully", response));
    }

    /**
     * Generate (or regenerate) a one-time QR verification token for an IN_PROGRESS pickup
     * owned by the authenticated provider organisation. Returns the raw token exactly once.
     */
    @PostMapping("/pickups/{pickupId}/verification-qr")
    public ResponseEntity<ApiResponse<GenerateVerificationTokenResponse>> generateVerificationQr(
            @PathVariable UUID pickupId
    ) {
        GenerateVerificationTokenResponse response =
                collectionVerificationService.generateVerificationToken(pickupId);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Verification QR token generated successfully", response));
    }
}
