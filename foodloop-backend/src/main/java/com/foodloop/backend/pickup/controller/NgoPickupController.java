package com.foodloop.backend.pickup.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.pickup.dto.PickupResponse;
import com.foodloop.backend.pickup.dto.PickupSummaryResponse;
import com.foodloop.backend.pickup.dto.SchedulePickupRequest;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.service.PickupService;
import com.foodloop.backend.verification.dto.CollectionVerificationResponse;
import com.foodloop.backend.verification.dto.VerifyCollectionRequest;
import com.foodloop.backend.verification.service.CollectionVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller exposing pickup scheduling, listing, and QR collection verification endpoints for verified NGOs.
 */
@RestController
@RequestMapping("/api/ngo")
public class NgoPickupController {

    private final PickupService pickupService;
    private final CollectionVerificationService collectionVerificationService;

    public NgoPickupController(
            PickupService pickupService,
            CollectionVerificationService collectionVerificationService
    ) {
        this.pickupService = pickupService;
        this.collectionVerificationService = collectionVerificationService;
    }

    /**
     * Schedule a pickup for an APPROVED donation request owned by the authenticated NGO.
     */
    @PostMapping("/requests/{requestId}/pickup")
    public ResponseEntity<ApiResponse<PickupResponse>> schedulePickup(
            @PathVariable UUID requestId,
            @Valid @RequestBody SchedulePickupRequest request
    ) {
        PickupResponse response = pickupService.schedulePickup(requestId, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Pickup scheduled successfully", response));
    }

    /**
     * List paginated pickups belonging to the authenticated NGO.
     */
    @GetMapping("/pickups/my")
    public ResponseEntity<ApiResponse<PagedResponse<PickupSummaryResponse>>> getMyPickups(
            @RequestParam(required = false) PickupStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PagedResponse<PickupSummaryResponse> response = pickupService.getMyNgoPickups(status, page, size);
        return ResponseEntity.ok(ApiResponse.success("NGO pickups retrieved successfully", response));
    }

    /**
     * Verify a one-time QR verification token scanned by an authorised NGO user,
     * completing the pickup and creating a permanent collection verification record.
     */
    @PostMapping("/pickups/verify-collection")
    public ResponseEntity<ApiResponse<CollectionVerificationResponse>> verifyCollection(
            @Valid @RequestBody VerifyCollectionRequest request
    ) {
        CollectionVerificationResponse response = collectionVerificationService.verifyCollection(request);
        return ResponseEntity.ok(ApiResponse.success("Collection verified and pickup completed successfully", response));
    }
}
