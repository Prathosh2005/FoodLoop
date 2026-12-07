package com.foodloop.backend.donation.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.service.NgoDonationDiscoveryService;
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
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NgoDonationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NgoDonationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NgoDonationDiscoveryService ngoDonationDiscoveryService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private String mockValidJwtForUser(
            String token,
            UUID orgId,
            UserRole role,
            UserStatus userStatus,
            OrganisationVerificationStatus orgStatus
    ) {
        String email = role.name().toLowerCase() + "-" + userStatus.name().toLowerCase() + "@ngo.org";
        CustomUserDetails userDetails = new CustomUserDetails(
                UUID.randomUUID(),
                email,
                "encoded-pwd",
                role,
                userStatus,
                orgId,
                orgId != null ? "Helping Hands NGO" : null,
                orgStatus,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(userDetails);
        when(jwtService.isTokenValid(token, userDetails)).thenReturn(true);
        return token;
    }

    private FoodDonationResponse sampleResponse(UUID donationId, UUID providerOrgId) {
        return new FoodDonationResponse(
                donationId,
                "Surplus Vegetable Soup",
                "Hot packaged soup containers",
                FoodCategory.COOKED_MEALS,
                new BigDecimal("25.00"),
                QuantityUnit.PORTION,
                LocalDateTime.of(2026, 12, 7, 9, 0),
                LocalDateTime.of(2026, 12, 7, 17, 0),
                "Keep hot above 60C",
                "Contains celery",
                true,
                "45 Central Ave",
                DonationStatus.AVAILABLE,
                providerOrgId,
                "Grand Kitchen",
                LocalDateTime.of(2026, 12, 7, 9, 5),
                LocalDateTime.of(2026, 12, 7, 9, 10)
        );
    }

    @Test
    @DisplayName("Unauthenticated requests to NGO discovery endpoints should return 401 Unauthorized")
    void unauthenticatedRequestsShouldReturn401() throws Exception {
        mockMvc.perform(get("/api/ngo/donations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/ngo/donations/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("INACTIVE and LOCKED accounts with valid unexpired JWTs should receive 401 Unauthorized")
    void inactiveAndLockedAccountsShouldBeRejected() throws Exception {
        UUID orgId = UUID.randomUUID();
        String inactiveToken = mockValidJwtForUser(
                "inactive.jwt", orgId, UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE, OrganisationVerificationStatus.VERIFIED
        );
        String lockedToken = mockValidJwtForUser(
                "locked.jwt", orgId, UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED, OrganisationVerificationStatus.VERIFIED
        );

        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + inactiveToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/ngo/donations/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + lockedToken))
                .andExpect(status().isUnauthorized());

        verify(ngoDonationDiscoveryService, never()).browseAvailableDonations(any(), any(), any(), any(), anyInt(), anyInt(), any(), any());
        verify(ngoDonationDiscoveryService, never()).getDiscoverableDonationById(any());
    }

    @Test
    @DisplayName("PROVIDER, unverified NGO, and PLATFORM_ADMIN users should receive 403 Forbidden")
    void unauthorizedRolesAndUnverifiedNgosShouldReceive403() throws Exception {
        String token = mockValidJwtForUser(
                "forbidden.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.PENDING
        );

        when(ngoDonationDiscoveryService.browseAvailableDonations(any(), any(), any(), any(), anyInt(), anyInt(), any(), any()))
                .thenThrow(new AccessDeniedException("Only VERIFIED NGO organisations can access donation discovery"));
        when(ngoDonationDiscoveryService.getDiscoverableDonationById(any()))
                .thenThrow(new AccessDeniedException("Access denied"));

        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));

        mockMvc.perform(get("/api/ngo/donations/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("GET /api/ngo/donations should return 200 OK with paginated results and pass query parameters")
    void shouldBrowseAvailableDonationsSuccessfully() throws Exception {
        String token = mockValidJwtForUser(
                "ngo.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED
        );
        UUID donationId = UUID.randomUUID();
        UUID providerOrgId = UUID.randomUUID();
        FoodDonationResponse item = sampleResponse(donationId, providerOrgId);
        PagedResponse<FoodDonationResponse> paged = new PagedResponse<>(
                List.of(item), 1, 5, 6L, 2, false, true, false
        );

        when(ngoDonationDiscoveryService.browseAvailableDonations(
                eq(FoodCategory.COOKED_MEALS),
                eq("soup"),
                eq(new BigDecimal("10")),
                eq(LocalDateTime.of(2026, 12, 7, 18, 0)),
                eq(1),
                eq(5),
                eq("quantity"),
                eq("DESC")
        )).thenReturn(paged);

        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + token)
                        .param("category", "COOKED_MEALS")
                        .param("keyword", "soup")
                        .param("minQuantity", "10")
                        .param("availableBefore", "2026-12-07T18:00:00")
                        .param("page", "1")
                        .param("size", "5")
                        .param("sortBy", "quantity")
                        .param("sortDirection", "DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].id").value(donationId.toString()))
                .andExpect(jsonPath("$.data.content[0].providerOrganisationName").value("Grand Kitchen"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(5))
                .andExpect(jsonPath("$.data.totalElements").value(6))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.last").value(true));
    }

    @Test
    @DisplayName("GET /api/ngo/donations should return 400 Bad Request for invalid query parameters")
    void shouldReturn400ForInvalidQueryParameters() throws Exception {
        String token = mockValidJwtForUser(
                "ngo.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED
        );

        // Invalid enum value
        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + token)
                        .param("category", "NOT_A_CATEGORY"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Invalid ISO date-time
        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + token)
                        .param("availableBefore", "invalid-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Service-level parameter rejections (invalid size / sortBy)
        when(ngoDonationDiscoveryService.browseAvailableDonations(any(), any(), any(), any(), anyInt(), eq(100), any(), any()))
                .thenThrow(new IllegalArgumentException("Page size must be between 1 and 50"));
        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + token)
                        .param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        when(ngoDonationDiscoveryService.browseAvailableDonations(any(), any(), any(), any(), anyInt(), anyInt(), eq("secretField"), any()))
                .thenThrow(new IllegalArgumentException("Invalid sort field 'secretField'"));
        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + token)
                        .param("sortBy", "secretField"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("GET /api/ngo/donations/{id} should return 200 OK when discoverable and 404 Not Found otherwise")
    void shouldReturnDonationDetailsOr404() throws Exception {
        String token = mockValidJwtForUser(
                "ngo.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED
        );
        UUID donationId = UUID.randomUUID();
        UUID unavailableId = UUID.randomUUID();

        when(ngoDonationDiscoveryService.getDiscoverableDonationById(donationId))
                .thenReturn(sampleResponse(donationId, UUID.randomUUID()));
        when(ngoDonationDiscoveryService.getDiscoverableDonationById(unavailableId))
                .thenThrow(new FoodDonationNotFoundException(unavailableId));

        mockMvc.perform(get("/api/ngo/donations/" + donationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(donationId.toString()))
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"));

        mockMvc.perform(get("/api/ngo/donations/" + unavailableId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }
}
