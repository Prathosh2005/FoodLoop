package com.foodloop.backend.donation.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.donation.dto.CreateFoodDonationRequest;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.dto.UpdateFoodDonationRequest;
import com.foodloop.backend.donation.service.FoodDonationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST controller exposing food donation management endpoints for authenticated PROVIDER organisations.
 */
@RestController
@RequestMapping("/api/donations")
public class FoodDonationController {

    private final FoodDonationService foodDonationService;

    public FoodDonationController(FoodDonationService foodDonationService) {
        this.foodDonationService = foodDonationService;
    }

    /**
     * Create a new food donation in DRAFT status for the authenticated provider organisation.
     *
     * @param request validated donation creation payload
     * @return 201 Created with the created donation DTO
     */
    @PostMapping
    public ResponseEntity<ApiResponse<FoodDonationResponse>> createDonation(
            @Valid @RequestBody CreateFoodDonationRequest request
    ) {
        FoodDonationResponse response = foodDonationService.createDonation(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Donation created successfully", response));
    }

    /**
     * Retrieve all food donations belonging to the authenticated provider organisation.
     *
     * @return 200 OK with the list of organisation donations
     */
    @GetMapping("/my")
    public ResponseEntity<ApiResponse<List<FoodDonationResponse>>> getMyDonations() {
        List<FoodDonationResponse> response = foodDonationService.getMyDonations();
        return ResponseEntity.ok(ApiResponse.success("Donations retrieved successfully", response));
    }

    /**
     * Retrieve a specific food donation belonging to the authenticated provider organisation.
     *
     * @param id unique identifier of the donation
     * @return 200 OK with the donation DTO
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FoodDonationResponse>> getDonationById(@PathVariable UUID id) {
        FoodDonationResponse response = foodDonationService.getDonationById(id);
        return ResponseEntity.ok(ApiResponse.success("Donation retrieved successfully", response));
    }

    /**
     * Update an eligible DRAFT food donation belonging to the authenticated provider organisation.
     *
     * @param id      unique identifier of the donation
     * @param request validated update payload
     * @return 200 OK with the updated donation DTO
     */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<FoodDonationResponse>> updateDonation(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateFoodDonationRequest request
    ) {
        FoodDonationResponse response = foodDonationService.updateDonation(id, request);
        return ResponseEntity.ok(ApiResponse.success("Donation updated successfully", response));
    }

    /**
     * Publish an eligible DRAFT donation (transitions DRAFT to AVAILABLE).
     *
     * @param id unique identifier of the donation
     * @return 200 OK with the published donation DTO
     */
    @PatchMapping("/{id}/publish")
    public ResponseEntity<ApiResponse<FoodDonationResponse>> publishDonation(@PathVariable UUID id) {
        FoodDonationResponse response = foodDonationService.publishDonation(id);
        return ResponseEntity.ok(ApiResponse.success("Donation published successfully", response));
    }

    /**
     * Cancel a donation if its current status permits cancellation.
     *
     * @param id unique identifier of the donation
     * @return 200 OK with the cancelled donation DTO
     */
    @PatchMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<FoodDonationResponse>> cancelDonation(@PathVariable UUID id) {
        FoodDonationResponse response = foodDonationService.cancelDonation(id);
        return ResponseEntity.ok(ApiResponse.success("Donation cancelled successfully", response));
    }
}
