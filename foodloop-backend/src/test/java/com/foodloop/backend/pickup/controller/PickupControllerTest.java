package com.foodloop.backend.pickup.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.dto.PickupResponse;
import com.foodloop.backend.pickup.dto.PickupStatusReasonRequest;
import com.foodloop.backend.pickup.dto.ReschedulePickupRequest;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.pickup.exception.PickupNotFoundException;
import com.foodloop.backend.pickup.service.PickupService;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PickupController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class PickupControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PickupService pickupService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private String mockValidJwt(String token, UUID orgId, UserRole role, UserStatus userStatus) {
        String email = role.name().toLowerCase() + "@example.com";
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", role, userStatus, orgId,
                "Test Org", OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(details);
        when(jwtService.isTokenValid(token, details)).thenReturn(true);
        return token;
    }

    private PickupResponse sampleResponse(UUID pickupId, PickupStatus status, String reason) {
        return new PickupResponse(
                pickupId, UUID.randomUUID(), UUID.randomUUID(), "Fresh Bread",
                new BigDecimal("10.00"), QuantityUnit.KG, UUID.randomUUID(), "City Bakery",
                UUID.randomUUID(), "Helping Hands NGO", LocalDateTime.of(2026, 12, 9, 10, 0),
                "12 Main St", "Dock 1", status, reason, LocalDateTime.now(), LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("Unauthenticated requests to /api/pickups/** return 401")
    void unauthenticatedRequestsReturn401() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/api/pickups/" + id)).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/pickups/" + id + "/confirm")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/pickups/" + id + "/start")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/pickups/{id} returns 200 for participant and 404 for non-participant or missing")
    void getPickupByIdHandlesParticipantAndNonParticipant() throws Exception {
        UUID pickupId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        String token = mockValidJwt("user.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        when(pickupService.getPickupById(pickupId))
                .thenReturn(sampleResponse(pickupId, PickupStatus.SCHEDULED, null));
        when(pickupService.getPickupById(missingId))
                .thenThrow(new PickupNotFoundException(missingId));

        mockMvc.perform(get("/api/pickups/" + pickupId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(pickupId.toString()));

        mockMvc.perform(get("/api/pickups/" + missingId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Confirm, reschedule, start, cancel, and fail endpoints enforce validation, actor permissions, and status mappings")
    void lifecycleEndpointsWorkAndEnforceErrors() throws Exception {
        UUID pickupId = UUID.randomUUID();
        String token = mockValidJwt("user.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        when(pickupService.confirmPickup(pickupId))
                .thenReturn(sampleResponse(pickupId, PickupStatus.CONFIRMED, null));
        when(pickupService.reschedulePickup(eq(pickupId), any(ReschedulePickupRequest.class)))
                .thenReturn(sampleResponse(pickupId, PickupStatus.SCHEDULED, "Moved 1 hour"));
        when(pickupService.startPickup(pickupId))
                .thenReturn(sampleResponse(pickupId, PickupStatus.IN_PROGRESS, null));
        when(pickupService.cancelPickup(eq(pickupId), any(PickupStatusReasonRequest.class)))
                .thenReturn(sampleResponse(pickupId, PickupStatus.CANCELLED, "Driver unavailable"));
        when(pickupService.failPickup(eq(pickupId), any(PickupStatusReasonRequest.class)))
                .thenReturn(sampleResponse(pickupId, PickupStatus.FAILED, "Kitchen closed"));

        mockMvc.perform(patch("/api/pickups/" + pickupId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(patch("/api/pickups/" + pickupId + "/reschedule")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduledPickupAt\":\"2026-12-09T11:00:00\",\"reason\":\"Moved 1 hour\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));

        mockMvc.perform(patch("/api/pickups/" + pickupId + "/start")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        mockMvc.perform(patch("/api/pickups/" + pickupId + "/cancel")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Driver unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(patch("/api/pickups/" + pickupId + "/fail")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Kitchen closed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"));

        // Blank cancel/fail reason rejected by @Valid (400)
        mockMvc.perform(patch("/api/pickups/" + pickupId + "/cancel")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/pickups/" + pickupId + "/fail")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Forbidden actor -> 403, invalid transition -> 400, conflict -> 409
        UUID forbiddenId = UUID.randomUUID();
        when(pickupService.confirmPickup(forbiddenId))
                .thenThrow(new AccessDeniedException("Only PROVIDER organisations can confirm pickups"));
        mockMvc.perform(patch("/api/pickups/" + forbiddenId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        UUID badStateId = UUID.randomUUID();
        when(pickupService.startPickup(badStateId))
                .thenThrow(new InvalidPickupOperationException("Only CONFIRMED pickups can be started"));
        mockMvc.perform(patch("/api/pickups/" + badStateId + "/start")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        UUID conflictId = UUID.randomUUID();
        when(pickupService.confirmPickup(conflictId))
                .thenThrow(new PickupConflictException("Parent donation has been cancelled"));
        mockMvc.perform(patch("/api/pickups/" + conflictId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }
}
