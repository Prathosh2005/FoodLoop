package com.foodloop.backend.request.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.exception.DuplicateResourceException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.request.dto.CreateDonationRequest;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.dto.DonationRequestSummaryResponse;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.DonationRequestNotFoundException;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NgoDonationRequestController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NgoDonationRequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DonationRequestService donationRequestService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private String mockValidJwt(String token, UUID orgId, UserRole role, UserStatus userStatus) {
        String email = role.name().toLowerCase() + "@ngo.org";
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", role, userStatus, orgId,
                orgId != null ? "Helping Hands NGO" : null,
                OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(details);
        when(jwtService.isTokenValid(token, details)).thenReturn(true);
        return token;
    }

    private DonationRequestResponse sampleResponse(UUID requestId, UUID donationId, UUID ngoId, DonationRequestStatus status) {
        return new DonationRequestResponse(
                requestId, donationId, "Fresh Bread", FoodCategory.BAKERY, new BigDecimal("20.00"),
                ngoId, "Helping Hands NGO", UUID.randomUUID(), "City Bakery",
                new BigDecimal("10.00"), QuantityUnit.KG, status,
                "For community kitchen", null, LocalDateTime.now(), LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("Unauthenticated and INACTIVE/LOCKED requests to NGO request endpoints should return 401")
    void unauthenticatedAndInactiveLockedShouldReturn401() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(post("/api/ngo/donations/" + id + "/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestedQuantity\": 5.00}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/ngo/requests/my"))
                .andExpect(status().isUnauthorized());

        String lockedToken = mockValidJwt("locked.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED);
        mockMvc.perform(patch("/api/ngo/requests/" + id + "/cancel")
                        .header("Authorization", "Bearer " + lockedToken))
                .andExpect(status().isUnauthorized());

        verify(donationRequestService, never()).cancelRequest(any());
    }

    @Test
    @DisplayName("POST /api/ngo/donations/{id}/requests should return 201 Created, 400 on invalid qty, 403 for unauthorized, 409 on duplicate")
    void shouldHandleSubmitDonationRequest() throws Exception {
        UUID ngoId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        UUID reqId = UUID.randomUUID();
        String token = mockValidJwt("ngo.jwt", ngoId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        when(donationRequestService.submitDonationRequest(eq(donationId), any(CreateDonationRequest.class)))
                .thenReturn(sampleResponse(reqId, donationId, ngoId, DonationRequestStatus.PENDING));

        mockMvc.perform(post("/api/ngo/donations/" + donationId + "/requests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestedQuantity\": 10.00, \"message\": \"For community kitchen\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(reqId.toString()))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        // Zero quantity fails @DecimalMin
        mockMvc.perform(post("/api/ngo/donations/" + donationId + "/requests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestedQuantity\": 0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Duplicate active request -> 409
        when(donationRequestService.submitDonationRequest(eq(donationId), any(CreateDonationRequest.class)))
                .thenThrow(new DuplicateResourceException("Active request already exists"));
        mockMvc.perform(post("/api/ngo/donations/" + donationId + "/requests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestedQuantity\": 10.00}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        // Unauthorized role -> 403
        when(donationRequestService.submitDonationRequest(eq(donationId), any(CreateDonationRequest.class)))
                .thenThrow(new AccessDeniedException("Only NGO organisations can submit donation requests"));
        mockMvc.perform(post("/api/ngo/donations/" + donationId + "/requests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestedQuantity\": 10.00}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/ngo/requests/my and /api/ngo/requests/{id} and PATCH cancel should return proper HTTP statuses")
    void shouldHandleGetAndCancelRequests() throws Exception {
        UUID ngoId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        UUID reqId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        String token = mockValidJwt("ngo.jwt", ngoId, UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE);

        DonationRequestSummaryResponse summary = new DonationRequestSummaryResponse(
                reqId, donationId, "Fresh Bread", ngoId, "Helping Hands NGO",
                new BigDecimal("10.00"), QuantityUnit.KG, DonationRequestStatus.PENDING,
                LocalDateTime.now(), LocalDateTime.now()
        );
        when(donationRequestService.getMyRequests(DonationRequestStatus.PENDING, 0, 10))
                .thenReturn(new PagedResponse<>(List.of(summary), 0, 10, 1L, 1, true, true, false));

        mockMvc.perform(get("/api/ngo/requests/my")
                        .header("Authorization", "Bearer " + token)
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(reqId.toString()))
                .andExpect(jsonPath("$.data.content[0].status").value("PENDING"));

        when(donationRequestService.getMyRequestById(reqId))
                .thenReturn(sampleResponse(reqId, donationId, ngoId, DonationRequestStatus.PENDING));
        when(donationRequestService.getMyRequestById(missingId))
                .thenThrow(new DonationRequestNotFoundException(missingId));

        mockMvc.perform(get("/api/ngo/requests/" + reqId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(reqId.toString()));

        mockMvc.perform(get("/api/ngo/requests/" + missingId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        when(donationRequestService.cancelRequest(reqId))
                .thenReturn(sampleResponse(reqId, donationId, ngoId, DonationRequestStatus.CANCELLED));
        when(donationRequestService.cancelRequest(missingId))
                .thenThrow(new InvalidDonationRequestException("Only PENDING requests can be cancelled"));

        mockMvc.perform(patch("/api/ngo/requests/" + reqId + "/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(patch("/api/ngo/requests/" + missingId + "/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}
