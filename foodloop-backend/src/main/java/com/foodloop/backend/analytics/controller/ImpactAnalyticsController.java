package com.foodloop.backend.analytics.controller;

import com.foodloop.backend.analytics.dto.CategoryBreakdownResponse;
import com.foodloop.backend.analytics.dto.ImpactOverviewResponse;
import com.foodloop.backend.analytics.dto.ImpactTrendsResponse;
import com.foodloop.backend.analytics.service.ImpactAnalyticsService;
import com.foodloop.backend.common.response.ApiResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * REST controller exposing organisation-scoped impact analytics endpoints.
 */
@RestController
@RequestMapping("/api/analytics/my")
public class ImpactAnalyticsController {

    private final ImpactAnalyticsService impactAnalyticsService;

    public ImpactAnalyticsController(ImpactAnalyticsService impactAnalyticsService) {
        this.impactAnalyticsService = impactAnalyticsService;
    }

    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<ImpactOverviewResponse>> getMyOverview() {
        ImpactOverviewResponse response = impactAnalyticsService.getMyOverview();
        return ResponseEntity.ok(ApiResponse.success("Impact analytics overview retrieved successfully", response));
    }

    @GetMapping("/category-breakdown")
    public ResponseEntity<ApiResponse<CategoryBreakdownResponse>> getMyCategoryBreakdown() {
        CategoryBreakdownResponse response = impactAnalyticsService.getMyCategoryBreakdown();
        return ResponseEntity.ok(ApiResponse.success("Category impact breakdown retrieved successfully", response));
    }

    @GetMapping("/trends")
    public ResponseEntity<ApiResponse<ImpactTrendsResponse>> getMyTrends(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        ImpactTrendsResponse response = impactAnalyticsService.getMyTrends(from, to);
        return ResponseEntity.ok(ApiResponse.success("Impact analytics trends retrieved successfully", response));
    }
}
