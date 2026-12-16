package com.foodloop.backend.analytics.controller;

import com.foodloop.backend.analytics.dto.CategoryBreakdownResponse;
import com.foodloop.backend.analytics.dto.CategoryImpactItem;
import com.foodloop.backend.analytics.dto.ImpactOverviewResponse;
import com.foodloop.backend.analytics.dto.ImpactTrendsResponse;
import com.foodloop.backend.analytics.dto.TrendDataPoint;
import com.foodloop.backend.analytics.dto.UnitQuantitySummary;
import com.foodloop.backend.analytics.service.ImpactAnalyticsService;
import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ImpactAnalyticsController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ImpactAnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ImpactAnalyticsService impactAnalyticsService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private String mockValidJwt(String token) {
        String email = "user@city.com";
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                UUID.randomUUID(), "City Bakery", OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(details);
        when(jwtService.isTokenValid(token, details)).thenReturn(true);
        return token;
    }

    @Test
    @DisplayName("Analytics endpoints enforce authentication, date validation, and role restrictions")
    void analyticsEndpointsBehaveCorrectly() throws Exception {
        mockMvc.perform(get("/api/analytics/my/overview"))
                .andExpect(status().isUnauthorized());

        String token = mockValidJwt("prov.jwt");
        UUID orgId = UUID.randomUUID();

        ImpactOverviewResponse overview = new ImpactOverviewResponse(
                orgId, "City Bakery", OrganisationType.PROVIDER,
                ImpactAnalyticsService.QUANTITY_SEMANTICS, 2L,
                new BigDecimal("15.00"), QuantityUnit.KG,
                List.of(new UnitQuantitySummary(QuantityUnit.KG, 2L, new BigDecimal("15.00"))),
                1L, 2L
        );
        when(impactAnalyticsService.getMyOverview()).thenReturn(overview);
        mockMvc.perform(get("/api/analytics/my/overview")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(2))
                .andExpect(jsonPath("$.data.recordedCollectedQuantity").value(15.00));

        CategoryBreakdownResponse categoryBreakdown = new CategoryBreakdownResponse(
                orgId, "City Bakery", OrganisationType.PROVIDER, ImpactAnalyticsService.QUANTITY_SEMANTICS,
                2L, List.of(new CategoryImpactItem(FoodCategory.BAKERY, QuantityUnit.KG, 2L, new BigDecimal("15.00")))
        );
        when(impactAnalyticsService.getMyCategoryBreakdown()).thenReturn(categoryBreakdown);
        mockMvc.perform(get("/api/analytics/my/category-breakdown")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.categories[0].foodCategory").value("BAKERY"));

        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 9);
        ImpactTrendsResponse trends = new ImpactTrendsResponse(
                orgId, "City Bakery", OrganisationType.PROVIDER, from, to,
                ImpactAnalyticsService.QUANTITY_SEMANTICS, 1L,
                List.of(new TrendDataPoint(to, QuantityUnit.KG, 1L, new BigDecimal("10.00")))
        );
        when(impactAnalyticsService.getMyTrends(from, to)).thenReturn(trends);
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-09")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.trends[0].date").value("2026-12-09"));

        doThrow(new IllegalArgumentException("'from' date cannot be after 'to' date"))
                .when(impactAnalyticsService).getMyTrends(to, from);
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", "2026-12-09")
                        .param("to", "2026-12-01")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        doThrow(new AccessDeniedException("Organisation is not verified"))
                .when(impactAnalyticsService).getMyOverview();
        mockMvc.perform(get("/api/analytics/my/overview")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }
}
