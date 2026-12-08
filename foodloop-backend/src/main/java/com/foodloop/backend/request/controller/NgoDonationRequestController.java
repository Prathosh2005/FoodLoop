package com.foodloop.backend.request.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.request.dto.CreateDonationRequest;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.dto.DonationRequestSummaryResponse;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.service.DonationRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller exposing donation request submission and management endpoints for verified NGOs.
 */
@RestController
@RequestMapping("/api/ngo")
public class NgoDonationRequestController {

    private final DonationRequestService donationRequestService;

    public NgoDonationRequestController(DonationRequestService donationRequestService) {
        this.donationRequestService = donationRequestService;
    }

    /**
     * Submit a request for a specific quantity of an available food donation.
     */
    @PostMapping("/donations/{donationId}/requests")
    public ResponseEntity<ApiResponse<DonationRequestResponse>> submitDonationRequest(
            @PathVariable UUID donationId,
            @Valid @RequestBody CreateDonationRequest request
    ) {
        DonationRequestResponse response = donationRequestService.submitDonationRequest(donationId, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Donation request submitted successfully", response));
    }

    /**
     * View paginated donation requests belonging to the authenticated NGO.
     */
    @GetMapping("/requests/my")
    public ResponseEntity<ApiResponse<PagedResponse<DonationRequestSummaryResponse>>> getMyRequests(
            @RequestParam(required = false) DonationRequestStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        PagedResponse<DonationRequestSummaryResponse> response =
                donationRequestService.getMyRequests(status, page, size);
        return ResponseEntity.ok(ApiResponse.success("Donation requests retrieved successfully", response));
    }

    /**
     * View details of a specific donation request owned by the authenticated NGO.
     */
    @GetMapping("/requests/{requestId}")
    public ResponseEntity<ApiResponse<DonationRequestResponse>> getMyRequestById(@PathVariable UUID requestId) {
        DonationRequestResponse response = donationRequestService.getMyRequestById(requestId);
        return ResponseEntity.ok(ApiResponse.success("Donation request retrieved successfully", response));
    }

    /**
     * Cancel a PENDING donation request owned by the authenticated NGO.
     */
    @PatchMapping("/requests/{requestId}/cancel")
    public ResponseEntity<ApiResponse<DonationRequestResponse>> cancelRequest(@PathVariable UUID requestId) {
        DonationRequestResponse response = donationRequestService.cancelRequest(requestId);
        return ResponseEntity.ok(ApiResponse.success("Donation request cancelled successfully", response));
    }
}
