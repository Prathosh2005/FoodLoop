package com.foodloop.backend.pickup.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.dto.PickupResponse;
import com.foodloop.backend.pickup.dto.PickupSummaryResponse;
import com.foodloop.backend.pickup.dto.SchedulePickupRequest;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.pickup.service.PickupService;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.verification.dto.CollectionVerificationResponse;
import com.foodloop.backend.verification.dto.VerifyCollectionRequest;
import com.foodloop.backend.verification.service.CollectionVerificationService;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NgoPickupController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NgoPickupControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PickupService pickupService;

    @MockitoBean
    private CollectionVerificationService collectionVerificationService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private String mockValidJwt(String token, UUID orgId, UserRole role, UserStatus userStatus) {
        String email = role.name().toLowerCase() + "@ngo.org";
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", role, userStatus, orgId,
                "Helping Hands NGO", OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(details);
        when(jwtService.isTokenValid(token, details)).thenReturn(true);
        return token;
    }

    @Test
    @DisplayName("Unauthenticated and INACTIVE/LOCKED users receive 401 on NGO pickup endpoints")
    void unauthenticatedAndDisabledRejectedWith401() throws Exception {
        UUID reqId = UUID.randomUUID();
        mockMvc.perform(post("/api/ngo/requests/" + reqId + "/pickup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduledPickupAt\":\"2026-12-09T10:00:00\",\"collectionAddress\":\"12 Main St\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/ngo/pickups/my"))
                .andExpect(status().isUnauthorized());

        String inactiveToken = mockValidJwt("inactive.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE);
        mockMvc.perform(get("/api/ngo/pickups/my")
                        .header("Authorization", "Bearer " + inactiveToken))
                .andExpect(status().isUnauthorized());

        verify(pickupService, never()).getMyNgoPickups(any(), eq(0), eq(20));
    }

    @Test
    @DisplayName("POST /api/ngo/requests/{id}/pickup returns 201 Created, 400 validation, 403 forbidden, and 409 conflict")
    void shouldSchedulePickup() throws Exception {
        UUID ngoId = UUID.randomUUID();
        UUID reqId = UUID.randomUUID();
        UUID pickupId = UUID.randomUUID();
        String token = mockValidJwt("ngo.jwt", ngoId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        PickupResponse response = new PickupResponse(
                pickupId, reqId, UUID.randomUUID(), "Fresh Bread", new BigDecimal("10.00"),
                QuantityUnit.KG, UUID.randomUUID(), "City Bakery", ngoId, "Helping Hands NGO",
                LocalDateTime.of(2026, 12, 9, 10, 0), "12 Main St", "Dock 1",
                PickupStatus.SCHEDULED, null, LocalDateTime.now(), LocalDateTime.now()
        );
        when(pickupService.schedulePickup(eq(reqId), any(SchedulePickupRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/ngo/requests/" + reqId + "/pickup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scheduledPickupAt": "2026-12-09T10:00:00",
                                  "collectionAddress": "12 Main St",
                                  "pickupInstructions": "Dock 1"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(pickupId.toString()))
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));

        // Blank address fails @Valid
        mockMvc.perform(post("/api/ngo/requests/" + reqId + "/pickup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduledPickupAt\":\"2026-12-09T10:00:00\",\"collectionAddress\":\"  \"}"))
                .andExpect(status().isBadRequest());

        // Duplicate pickup conflict -> 409
        when(pickupService.schedulePickup(eq(reqId), any(SchedulePickupRequest.class)))
                .thenThrow(new PickupConflictException("Active pickup already exists"));
        mockMvc.perform(post("/api/ngo/requests/" + reqId + "/pickup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduledPickupAt\":\"2026-12-09T10:00:00\",\"collectionAddress\":\"12 Main St\"}"))
                .andExpect(status().isConflict());

        // Non-NGO -> 403
        when(pickupService.schedulePickup(eq(reqId), any(SchedulePickupRequest.class)))
                .thenThrow(new AccessDeniedException("Only NGO organisations can schedule pickups"));
        mockMvc.perform(post("/api/ngo/requests/" + reqId + "/pickup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduledPickupAt\":\"2026-12-09T10:00:00\",\"collectionAddress\":\"12 Main St\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/ngo/pickups/my returns paginated NGO pickups with default page=0, size=20 and optional status filter")
    void shouldGetMyNgoPickups() throws Exception {
        String token = mockValidJwt("ngo.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE);
        UUID pickupId = UUID.randomUUID();
        PickupSummaryResponse summary = new PickupSummaryResponse(
                pickupId, UUID.randomUUID(), UUID.randomUUID(), "Fresh Bread",
                new BigDecimal("10.00"), QuantityUnit.KG, "City Bakery", "Helping Hands NGO",
                LocalDateTime.of(2026, 12, 9, 10, 0), "12 Main St", PickupStatus.CONFIRMED,
                LocalDateTime.now(), LocalDateTime.now()
        );
        when(pickupService.getMyNgoPickups(PickupStatus.CONFIRMED, 0, 20))
                .thenReturn(new PagedResponse<>(List.of(summary), 0, 20, 1L, 1, true, true, false));

        mockMvc.perform(get("/api/ngo/pickups/my")
                        .header("Authorization", "Bearer " + token)
                        .param("status", "CONFIRMED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].id").value(pickupId.toString()))
                .andExpect(jsonPath("$.data.size").value(20));

        when(pickupService.getMyNgoPickups(null, 0, 100))
                .thenThrow(new IllegalArgumentException("Page size must be between 1 and 50"));
        mockMvc.perform(get("/api/ngo/pickups/my")
                        .header("Authorization", "Bearer " + token)
                        .param("size", "100"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/ngo/pickups/verify-collection enforces auth, validation, role restrictions, and hides hashes")
    void shouldVerifyCollection() throws Exception {
        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationToken\":\"sample-token\"}"))
                .andExpect(status().isUnauthorized());

        String token = mockValidJwt("ngo.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        UUID pickupId = UUID.randomUUID();
        UUID verificationId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 45);
        CollectionVerificationResponse response = new CollectionVerificationResponse(
                verificationId, pickupId, UUID.randomUUID(), UUID.randomUUID(), "Fresh Bread",
                new BigDecimal("10.00"), QuantityUnit.KG, UUID.randomUUID(), "City Bakery",
                UUID.randomUUID(), "Helping Hands NGO", UUID.randomUUID(), PickupStatus.COMPLETED,
                now, now, "QR_TOKEN", Boolean.TRUE
        );
        when(collectionVerificationService.verifyCollection(any(VerifyCollectionRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationToken\":\"sample-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.verificationId").value(verificationId.toString()))
                .andExpect(jsonPath("$.data.pickupStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.tokenConsumed").value(true))
                .andExpect(jsonPath("$.data.tokenHash").doesNotExist())
                .andExpect(jsonPath("$.data.verificationToken").doesNotExist());

        // Blank token rejected by @Valid
        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationToken\":\"   \"}"))
                .andExpect(status().isBadRequest());

        // Invalid/expired/consumed generic failure -> 400
        doThrow(new InvalidPickupOperationException(CollectionVerificationService.GENERIC_VERIFICATION_ERROR))
                .when(collectionVerificationService).verifyCollection(any(VerifyCollectionRequest.class));
        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationToken\":\"bad-token\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(CollectionVerificationService.GENERIC_VERIFICATION_ERROR));

        // Non-NGO -> 403
        doThrow(new AccessDeniedException("Only NGO organisations can verify food collection"))
                .when(collectionVerificationService).verifyCollection(any(VerifyCollectionRequest.class));
        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationToken\":\"sample-token\"}"))
                .andExpect(status().isForbidden());
    }
}
