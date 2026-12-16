package com.foodloop.backend.pickup.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.dto.PickupSummaryResponse;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.exception.PickupNotFoundException;
import com.foodloop.backend.pickup.service.PickupService;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.verification.dto.GenerateVerificationTokenResponse;
import com.foodloop.backend.verification.service.CollectionVerificationService;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProviderPickupController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class ProviderPickupControllerTest {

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

    @Test
    @DisplayName("GET /api/provider/pickups/my enforces authentication, role restrictions, and returns paginated pickups")
    void shouldGetMyProviderPickups() throws Exception {
        mockMvc.perform(get("/api/provider/pickups/my"))
                .andExpect(status().isUnauthorized());

        String lockedToken = mockValidJwt("locked.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED);
        mockMvc.perform(get("/api/provider/pickups/my")
                        .header("Authorization", "Bearer " + lockedToken))
                .andExpect(status().isUnauthorized());

        String token = mockValidJwt("prov.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        UUID pickupId = UUID.randomUUID();
        PickupSummaryResponse summary = new PickupSummaryResponse(
                pickupId, UUID.randomUUID(), UUID.randomUUID(), "Fresh Bread",
                new BigDecimal("10.00"), QuantityUnit.KG, "City Bakery", "Helping Hands NGO",
                LocalDateTime.of(2026, 12, 9, 10, 0), "12 Main St", PickupStatus.SCHEDULED,
                LocalDateTime.now(), LocalDateTime.now()
        );
        when(pickupService.getMyProviderPickups(PickupStatus.SCHEDULED, 0, 20))
                .thenReturn(new PagedResponse<>(List.of(summary), 0, 20, 1L, 1, true, true, false));

        mockMvc.perform(get("/api/provider/pickups/my")
                        .header("Authorization", "Bearer " + token)
                        .param("status", "SCHEDULED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].id").value(pickupId.toString()))
                .andExpect(jsonPath("$.data.size").value(20));

        when(pickupService.getMyProviderPickups(any(), anyInt(), anyInt()))
                .thenThrow(new AccessDeniedException("Only PROVIDER organisations can view provider pickups"));
        mockMvc.perform(get("/api/provider/pickups/my")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/provider/pickups/{pickupId}/verification-qr generates one-time token and enforces 401/403/404/400")
    void shouldGenerateVerificationQr() throws Exception {
        UUID pickupId = UUID.randomUUID();

        mockMvc.perform(post("/api/provider/pickups/{pickupId}/verification-qr", pickupId))
                .andExpect(status().isUnauthorized());

        String token = mockValidJwt("prov.jwt", UUID.randomUUID(), UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        LocalDateTime expiresAt = LocalDateTime.of(2026, 12, 9, 11, 30);
        GenerateVerificationTokenResponse response = new GenerateVerificationTokenResponse(
                pickupId, "raw-ephemeral-token", expiresAt, 30L, PickupStatus.IN_PROGRESS
        );
        when(collectionVerificationService.generateVerificationToken(pickupId)).thenReturn(response);

        mockMvc.perform(post("/api/provider/pickups/{pickupId}/verification-qr", pickupId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.pickupId").value(pickupId.toString()))
                .andExpect(jsonPath("$.data.verificationToken").value("raw-ephemeral-token"))
                .andExpect(jsonPath("$.data.pickupStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.tokenHash").doesNotExist());

        doThrow(new PickupNotFoundException(pickupId))
                .when(collectionVerificationService).generateVerificationToken(pickupId);
        mockMvc.perform(post("/api/provider/pickups/{pickupId}/verification-qr", pickupId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        doThrow(new InvalidPickupOperationException("Pickup must be IN_PROGRESS"))
                .when(collectionVerificationService).generateVerificationToken(pickupId);
        mockMvc.perform(post("/api/provider/pickups/{pickupId}/verification-qr", pickupId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        doThrow(new AccessDeniedException("Only PROVIDER organisations can generate tokens"))
                .when(collectionVerificationService).generateVerificationToken(pickupId);
        mockMvc.perform(post("/api/provider/pickups/{pickupId}/verification-qr", pickupId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }
}
