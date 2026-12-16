package com.foodloop.backend.organization.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.organization.dto.AdminOrganisationDecisionNoteRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationDetailResponse;
import com.foodloop.backend.organization.dto.AdminOrganisationReasonRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationSummaryResponse;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.service.AdminOrganisationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Administrative controller exposing PLATFORM_ADMIN endpoints for reviewing and verifying
 * registered Provider and NGO organisations.
 */
@RestController
@RequestMapping("/api/admin/organisations")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class AdminOrganisationController {

    private final AdminOrganisationService adminOrganisationService;

    public AdminOrganisationController(AdminOrganisationService adminOrganisationService) {
        this.adminOrganisationService = adminOrganisationService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<AdminOrganisationSummaryResponse>>> listOrganisations(
            @RequestParam(required = false) OrganisationVerificationStatus status,
            @RequestParam(required = false) OrganisationType type,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir
    ) {
        PagedResponse<AdminOrganisationSummaryResponse> response = adminOrganisationService.listOrganisations(
                status,
                type,
                keyword,
                page,
                size,
                sortBy,
                sortDir
        );
        return ResponseEntity.ok(ApiResponse.success("Organisations retrieved successfully", response));
    }

    @GetMapping("/{organisationId}")
    public ResponseEntity<ApiResponse<AdminOrganisationDetailResponse>> getOrganisationDetail(
            @PathVariable UUID organisationId
    ) {
        AdminOrganisationDetailResponse response = adminOrganisationService.getOrganisationDetail(organisationId);
        return ResponseEntity.ok(ApiResponse.success("Organisation details retrieved successfully", response));
    }

    @PatchMapping("/{organisationId}/approve")
    public ResponseEntity<ApiResponse<AdminOrganisationDetailResponse>> approveOrganisation(
            @PathVariable UUID organisationId,
            @Valid @RequestBody(required = false) AdminOrganisationDecisionNoteRequest request
    ) {
        AdminOrganisationDetailResponse response = adminOrganisationService.approveOrganisation(organisationId, request);
        return ResponseEntity.ok(ApiResponse.success("Organisation approved successfully", response));
    }

    @PatchMapping("/{organisationId}/reject")
    public ResponseEntity<ApiResponse<AdminOrganisationDetailResponse>> rejectOrganisation(
            @PathVariable UUID organisationId,
            @Valid @RequestBody AdminOrganisationReasonRequest request
    ) {
        AdminOrganisationDetailResponse response = adminOrganisationService.rejectOrganisation(organisationId, request);
        return ResponseEntity.ok(ApiResponse.success("Organisation rejected successfully", response));
    }
}
