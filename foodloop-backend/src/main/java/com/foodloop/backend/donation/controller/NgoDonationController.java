package com.foodloop.backend.donation.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.service.NgoDonationDiscoveryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * REST controller exposing surplus food donation discovery endpoints for authenticated and verified NGOs.
 */
@RestController
@RequestMapping("/api/ngo/donations")
public class NgoDonationController {

    private final NgoDonationDiscoveryService ngoDonationDiscoveryService;

    public NgoDonationController(NgoDonationDiscoveryService ngoDonationDiscoveryService) {
        this.ngoDonationDiscoveryService = ngoDonationDiscoveryService;
    }

    /**
     * Browse available, non-expired surplus food donations posted by verified providers.
     *
     * @param category        optional FoodCategory filter
     * @param keyword         optional keyword search on title and description
     * @param minQuantity     optional minimum available quantity
     * @param availableBefore optional ISO-8601 collection deadline upper bound
     * @param page            zero-based page index (default 0)
     * @param size            page size between 1 and 50 (default 10)
     * @param sortBy          whitelisted sort field: createdAt, availableUntil, quantity (default availableUntil)
     * @param sortDirection   sort direction: ASC or DESC (default ASC)
     * @return 200 OK with paginated FoodDonationResponse items
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<FoodDonationResponse>>> browseAvailableDonations(
            @RequestParam(required = false) FoodCategory category,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) BigDecimal minQuantity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime availableBefore,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "availableUntil") String sortBy,
            @RequestParam(defaultValue = "ASC") String sortDirection
    ) {
        PagedResponse<FoodDonationResponse> response = ngoDonationDiscoveryService.browseAvailableDonations(
                category,
                keyword,
                minQuantity,
                availableBefore,
                page,
                size,
                sortBy,
                sortDirection
        );
        return ResponseEntity.ok(ApiResponse.success("Available donations retrieved successfully", response));
    }

    /**
     * View full details of a single discoverable food donation.
     *
     * @param donationId unique identifier of the donation
     * @return 200 OK with FoodDonationResponse if discoverable, or 404 Not Found otherwise
     */
    @GetMapping("/{donationId}")
    public ResponseEntity<ApiResponse<FoodDonationResponse>> getDiscoverableDonationById(
            @PathVariable UUID donationId
    ) {
        FoodDonationResponse response = ngoDonationDiscoveryService.getDiscoverableDonationById(donationId);
        return ResponseEntity.ok(ApiResponse.success("Donation details retrieved successfully", response));
    }
}
