package com.foodloop.backend.request.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.dto.DonationRequestSummaryResponse;
import com.foodloop.backend.request.dto.RejectDonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.service.DonationRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller exposing incoming donation request management endpoints for verified PROVIDERs.
 */
@RestController
@RequestMapping("/api")
public class ProviderDonationRequestController {

    private final DonationRequestService donationRequestService;

    public ProviderDonationRequestController(DonationRequestService donationRequestService) {
        this.donationRequestService = donationRequestService;
    }

    /**
     * View incoming paginated requests for a food donation owned by the authenticated provider.
     */
    @GetMapping("/donations/{donationId}/requests")
    public ResponseEntity<ApiResponse<PagedResponse<DonationRequestSummaryResponse>>> getRequestsForDonation(
            @PathVariable UUID donationId,
            @RequestParam(required = false) DonationRequestStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        PagedResponse<DonationRequestSummaryResponse> response =
                donationRequestService.getRequestsForDonation(donationId, status, page, size);
        return ResponseEntity.ok(ApiResponse.success("Incoming donation requests retrieved successfully", response));
    }

    /**
     * Approve a PENDING donation request under pessimistic donation row locking.
     */
    @PatchMapping("/donation-requests/{requestId}/approve")
    public ResponseEntity<ApiResponse<DonationRequestResponse>> approveRequest(@PathVariable UUID requestId) {
        DonationRequestResponse response = donationRequestService.approveRequest(requestId);
        return ResponseEntity.ok(ApiResponse.success("Donation request approved successfully", response));
    }

    /**
     * Reject a PENDING donation request with an optional provider response message.
     */
    @PatchMapping("/donation-requests/{requestId}/reject")
    public ResponseEntity<ApiResponse<DonationRequestResponse>> rejectRequest(
            @PathVariable UUID requestId,
            @Valid @RequestBody(required = false) RejectDonationRequest rejectDto
    ) {
        DonationRequestResponse response = donationRequestService.rejectRequest(requestId, rejectDto);
        return ResponseEntity.ok(ApiResponse.success("Donation request rejected successfully", response));
    }
}
