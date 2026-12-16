package com.foodloop.backend.request.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.dto.DonationRequestSummaryResponse;
import com.foodloop.backend.request.dto.RejectDonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.InsufficientDonationQuantityException;
import com.foodloop.backend.request.exception.InvalidDonationRequestException;
import com.foodloop.backend.request.service.DonationRequestService;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProviderDonationRequestController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ProviderDonationRequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DonationRequestService donationRequestService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private String mockValidJwt(String token, UUID orgId, UserRole role, UserStatus userStatus) {
        String email = role.name().toLowerCase() + "@provider.com";
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", role, userStatus, orgId,
                "City Bakery", OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(details);
        when(jwtService.isTokenValid(token, details)).thenReturn(true);
        return token;
    }

    private DonationRequestResponse sampleResponse(
            UUID requestId,
            UUID donationId,
            UUID providerId,
            DonationRequestStatus status,
            String providerResponse
    ) {
        return new DonationRequestResponse(
                requestId, donationId, "Fresh Bread", FoodCategory.BAKERY, new BigDecimal("20.00"),
                UUID.randomUUID(), "Helping Hands NGO", providerId, "City Bakery",
                new BigDecimal("10.00"), QuantityUnit.KG, status,
                "For community kitchen", providerResponse, LocalDateTime.now(), LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("Unauthenticated requests to provider request endpoints should return 401")
    void unauthenticatedRequestsShouldReturn401() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/api/donations/" + id + "/requests"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/donation-requests/" + id + "/approve"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/donation-requests/" + id + "/reject"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/donations/{id}/requests should return 200 OK for owned donation and 404/403 on restrictions")
    void shouldListIncomingRequestsForDonation() throws Exception {
        UUID providerId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        UUID otherDonationId = UUID.randomUUID();
        UUID reqId = UUID.randomUUID();
        String token = mockValidJwt("provider.jwt", providerId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        DonationRequestSummaryResponse pendingSummary = new DonationRequestSummaryResponse(
                reqId, donationId, "Fresh Bread", UUID.randomUUID(), "Helping Hands NGO",
                new BigDecimal("10.00"), QuantityUnit.KG, DonationRequestStatus.PENDING,
                "Pickup van arrives at 16:30", null,
                LocalDateTime.now(), LocalDateTime.now()
        );
        UUID rejectedReqId = UUID.randomUUID();
        DonationRequestSummaryResponse rejectedSummary = new DonationRequestSummaryResponse(
                rejectedReqId, donationId, "Fresh Bread", UUID.randomUUID(), "Hope Shelter",
                new BigDecimal("5.00"), QuantityUnit.KG, DonationRequestStatus.REJECTED,
                null, "All portions already committed",
                LocalDateTime.now(), LocalDateTime.now()
        );
        when(donationRequestService.getRequestsForDonation(donationId, DonationRequestStatus.PENDING, 0, 10))
                .thenReturn(new PagedResponse<>(List.of(pendingSummary), 0, 10, 1L, 1, true, true, false));
        when(donationRequestService.getRequestsForDonation(donationId, null, 0, 10))
                .thenReturn(new PagedResponse<>(List.of(pendingSummary, rejectedSummary), 0, 10, 2L, 1, true, true, false));
        when(donationRequestService.getRequestsForDonation(otherDonationId, null, 0, 10))
                .thenThrow(new FoodDonationNotFoundException(otherDonationId));

        mockMvc.perform(get("/api/donations/" + donationId + "/requests")
                        .header("Authorization", "Bearer " + token)
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(reqId.toString()))
                .andExpect(jsonPath("$.data.content[0].message").value("Pickup van arrives at 16:30"))
                .andExpect(jsonPath("$.data.content[0].providerResponse").doesNotExist())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(get("/api/donations/" + donationId + "/requests")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[1].id").value(rejectedReqId.toString()))
                .andExpect(jsonPath("$.data.content[1].message").doesNotExist())
                .andExpect(jsonPath("$.data.content[1].providerResponse").value("All portions already committed"));

        mockMvc.perform(get("/api/donations/" + otherDonationId + "/requests")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PATCH /api/donation-requests/{id}/approve should return 200 OK, 409 on insufficient quantity, 403 for unverified, 400 for invalid state")
    void shouldHandleApproveRequest() throws Exception {
        UUID providerId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        UUID okId = UUID.randomUUID();
        UUID conflictId = UUID.randomUUID();
        UUID unverifiedId = UUID.randomUUID();
        UUID invalidStateId = UUID.randomUUID();
        String token = mockValidJwt("provider.jwt", providerId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        when(donationRequestService.approveRequest(okId))
                .thenReturn(sampleResponse(okId, donationId, providerId, DonationRequestStatus.APPROVED, null));
        when(donationRequestService.approveRequest(conflictId))
                .thenThrow(new InsufficientDonationQuantityException("Insufficient remaining donation quantity"));
        when(donationRequestService.approveRequest(unverifiedId))
                .thenThrow(new AccessDeniedException("Organisation is not verified"));
        when(donationRequestService.approveRequest(invalidStateId))
                .thenThrow(new InvalidDonationRequestException("Only PENDING requests can be approved"));

        mockMvc.perform(patch("/api/donation-requests/" + okId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(patch("/api/donation-requests/" + conflictId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(patch("/api/donation-requests/" + unverifiedId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/donation-requests/" + invalidStateId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PATCH /api/donation-requests/{id}/reject should return 200 OK with optional providerResponse and 400 on validation error")
    void shouldHandleRejectRequest() throws Exception {
        UUID providerId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        UUID reqId = UUID.randomUUID();
        String token = mockValidJwt("provider.jwt", providerId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        when(donationRequestService.rejectRequest(eq(reqId), any(RejectDonationRequest.class)))
                .thenReturn(sampleResponse(
                        reqId, donationId, providerId, DonationRequestStatus.REJECTED,
                        "We cannot fulfil this request at the moment."
                ));

        mockMvc.perform(patch("/api/donation-requests/" + reqId + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerResponse\": \"We cannot fulfil this request at the moment.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.providerResponse").value("We cannot fulfil this request at the moment."));

        // Oversized providerResponse fails @Size(max = 500)
        String oversized = "{\"providerResponse\": \"" + "x".repeat(501) + "\"}";
        mockMvc.perform(patch("/api/donation-requests/" + reqId + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversized))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}
