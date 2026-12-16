package com.foodloop.backend.pickup.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.pickup.dto.PickupResponse;
import com.foodloop.backend.pickup.dto.PickupStatusReasonRequest;
import com.foodloop.backend.pickup.dto.ReschedulePickupRequest;
import com.foodloop.backend.pickup.service.PickupService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller exposing shared and role-specific pickup lifecycle endpoints.
 * Pickup completion is intentionally omitted and reserved for Module 6 QR verification.
 */
@RestController
@RequestMapping("/api/pickups")
public class PickupController {

    private final PickupService pickupService;

    public PickupController(PickupService pickupService) {
        this.pickupService = pickupService;
    }

    /**
     * Retrieve details of a pickup for an authorised participating organisation (NGO or Provider).
     */
    @GetMapping("/{pickupId}")
    public ResponseEntity<ApiResponse<PickupResponse>> getPickupById(@PathVariable UUID pickupId) {
        PickupResponse response = pickupService.getPickupById(pickupId);
        return ResponseEntity.ok(ApiResponse.success("Pickup retrieved successfully", response));
    }

    /**
     * Provider confirms a SCHEDULED pickup (SCHEDULED -> CONFIRMED).
     */
    @PatchMapping("/{pickupId}/confirm")
    public ResponseEntity<ApiResponse<PickupResponse>> confirmPickup(@PathVariable UUID pickupId) {
        PickupResponse response = pickupService.confirmPickup(pickupId);
        return ResponseEntity.ok(ApiResponse.success("Pickup confirmed successfully", response));
    }

    /**
     * NGO reschedules a CONFIRMED pickup back to SCHEDULED so the provider must confirm again.
     */
    @PatchMapping("/{pickupId}/reschedule")
    public ResponseEntity<ApiResponse<PickupResponse>> reschedulePickup(
            @PathVariable UUID pickupId,
            @Valid @RequestBody ReschedulePickupRequest request
    ) {
        PickupResponse response = pickupService.reschedulePickup(pickupId, request);
        return ResponseEntity.ok(ApiResponse.success("Pickup rescheduled successfully", response));
    }

    /**
     * NGO starts a CONFIRMED pickup (CONFIRMED -> IN_PROGRESS).
     */
    @PatchMapping("/{pickupId}/start")
    public ResponseEntity<ApiResponse<PickupResponse>> startPickup(@PathVariable UUID pickupId) {
        PickupResponse response = pickupService.startPickup(pickupId);
        return ResponseEntity.ok(ApiResponse.success("Pickup started successfully", response));
    }

    /**
     * Either participating organisation cancels a SCHEDULED or CONFIRMED pickup with a required reason.
     */
    @PatchMapping("/{pickupId}/cancel")
    public ResponseEntity<ApiResponse<PickupResponse>> cancelPickup(
            @PathVariable UUID pickupId,
            @Valid @RequestBody PickupStatusReasonRequest request
    ) {
        PickupResponse response = pickupService.cancelPickup(pickupId, request);
        return ResponseEntity.ok(ApiResponse.success("Pickup cancelled successfully", response));
    }

    /**
     * Either participating organisation marks a SCHEDULED, CONFIRMED, or IN_PROGRESS pickup as FAILED.
     */
    @PatchMapping("/{pickupId}/fail")
    public ResponseEntity<ApiResponse<PickupResponse>> failPickup(
            @PathVariable UUID pickupId,
            @Valid @RequestBody PickupStatusReasonRequest request
    ) {
        PickupResponse response = pickupService.failPickup(pickupId, request);
        return ResponseEntity.ok(ApiResponse.success("Pickup marked as failed", response));
    }
}
