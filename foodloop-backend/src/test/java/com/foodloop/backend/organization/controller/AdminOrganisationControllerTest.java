package com.foodloop.backend.organization.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.organization.dto.AdminOrganisationDecisionNoteRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationDetailResponse;
import com.foodloop.backend.organization.dto.AdminOrganisationReasonRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationSummaryResponse;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.exception.InvalidOrganisationOperationException;
import com.foodloop.backend.organization.service.AdminOrganisationService;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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

@WebMvcTest(AdminOrganisationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminOrganisationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminOrganisationService adminOrganisationService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    private String mockPrincipal(UserRole role, UUID orgId, OrganisationVerificationStatus orgStatus) {
        String token = "jwt-" + role.name() + "-" + (orgId != null ? orgId : "admin");
        String email = role.name().toLowerCase() + "@foodloop.local";
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(),
                email,
                "encoded",
                role,
                UserStatus.ACTIVE,
                orgId,
                orgId != null ? "Org" : null,
                orgStatus,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(details);
        when(jwtService.isTokenValid(token, details)).thenReturn(true);
        return token;
    }

    @Test
    @DisplayName("Unauthenticated requests to /api/admin/organisations/** return 401")
    void unauthenticatedRequestsReturn401() throws Exception {
        UUID orgId = UUID.randomUUID();
        mockMvc.perform(get("/api/admin/organisations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/organisations/{id}", orgId)).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/organisations/{id}/approve", orgId)).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/organisations/{id}/reject", orgId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Incomplete\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("ORGANIZATION_ADMIN and ORGANIZATION_MEMBER (Provider and NGO) receive 403 Forbidden")
    void organisationUsersReceive403() throws Exception {
        UUID orgId = UUID.randomUUID();
        String providerAdminJwt = mockPrincipal(UserRole.ORGANIZATION_ADMIN, UUID.randomUUID(), OrganisationVerificationStatus.VERIFIED);
        String ngoMemberJwt = mockPrincipal(UserRole.ORGANIZATION_MEMBER, UUID.randomUUID(), OrganisationVerificationStatus.VERIFIED);

        for (String jwt : List.of(providerAdminJwt, ngoMemberJwt)) {
            mockMvc.perform(get("/api/admin/organisations").header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/organisations/{id}", orgId).header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/admin/organisations/{id}/approve", orgId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/admin/organisations/{id}/reject", orgId)
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Not allowed\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("Active PLATFORM_ADMIN can list, inspect detail, approve, and reject organisations")
    void platformAdminOperationsSucceed() throws Exception {
        String adminJwt = mockPrincipal(UserRole.PLATFORM_ADMIN, null, null);
        UUID orgId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.of(2026, 12, 10, 12, 0);

        AdminOrganisationSummaryResponse summary = new AdminOrganisationSummaryResponse(
                orgId, "Sunrise Bakery", OrganisationType.PROVIDER, "sun@bakery.org",
                "PROV-100", OrganisationVerificationStatus.PENDING, null, now, now
        );
        when(adminOrganisationService.listOrganisations(
                OrganisationVerificationStatus.PENDING, OrganisationType.PROVIDER, "sun", 0, 20, "createdAt", "DESC"
        )).thenReturn(new PagedResponse<>(List.of(summary), 0, 20, 1, 1, true, true, false));

        mockMvc.perform(get("/api/admin/organisations")
                        .param("status", "PENDING")
                        .param("type", "PROVIDER")
                        .param("keyword", "sun")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].id").value(orgId.toString()))
                .andExpect(jsonPath("$.data.content[0].verificationStatus").value("PENDING"));

        AdminOrganisationDetailResponse approvedDetail = new AdminOrganisationDetailResponse(
                orgId, "Sunrise Bakery", OrganisationType.PROVIDER, "sun@bakery.org", "PROV-100",
                OrganisationVerificationStatus.VERIFIED, "Desc", "555-1111", "10 Market St",
                now, now, "Docs ok", UUID.randomUUID(), "Platform Admin", "platform_admin@foodloop.local", now, now
        );
        when(adminOrganisationService.getOrganisationDetail(orgId)).thenReturn(approvedDetail);
        when(adminOrganisationService.approveOrganisation(eq(orgId), any())).thenReturn(approvedDetail);

        mockMvc.perform(get("/api/admin/organisations/{id}", orgId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registrationNumber").value("PROV-100"));

        mockMvc.perform(patch("/api/admin/organisations/{id}/approve", orgId)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNote\":\"Docs ok\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.reviewReason").value("Docs ok"));

        AdminOrganisationDetailResponse rejectedDetail = new AdminOrganisationDetailResponse(
                orgId, "Sunrise Bakery", OrganisationType.PROVIDER, "sun@bakery.org", "PROV-100",
                OrganisationVerificationStatus.REJECTED, "Desc", "555-1111", "10 Market St",
                null, now, "Missing permit", UUID.randomUUID(), "Platform Admin", "platform_admin@foodloop.local", now, now
        );
        when(adminOrganisationService.rejectOrganisation(eq(orgId), any(AdminOrganisationReasonRequest.class)))
                .thenReturn(rejectedDetail);

        mockMvc.perform(patch("/api/admin/organisations/{id}/reject", orgId)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Missing permit\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.data.reviewReason").value("Missing permit"));
    }

    @Test
    @DisplayName("Invalid UUID, blank/oversized reason, invalid transition, missing org (404), and lock conflict (409) map cleanly")
    void validationNotFoundAndConflictResponses() throws Exception {
        String adminJwt = mockPrincipal(UserRole.PLATFORM_ADMIN, null, null);
        UUID orgId = UUID.randomUUID();

        // Invalid UUID -> 400
        mockMvc.perform(get("/api/admin/organisations/not-a-uuid")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        // Blank rejection reason -> 400 validation
        mockMvc.perform(patch("/api/admin/organisations/{id}/reject", orgId)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.reason").exists());

        // Oversized approve note -> 400 validation
        String oversized = "x".repeat(501);
        mockMvc.perform(patch("/api/admin/organisations/{id}/approve", orgId)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNote\":\"" + oversized + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.reviewNote").exists());

        // Invalid sort/page from service -> 400
        when(adminOrganisationService.listOrganisations(null, null, null, -1, 20, "createdAt", "DESC"))
                .thenThrow(new IllegalArgumentException("Page index must not be negative"));
        mockMvc.perform(get("/api/admin/organisations")
                        .param("page", "-1")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        // Missing org -> 404
        when(adminOrganisationService.getOrganisationDetail(orgId))
                .thenThrow(new ResourceNotFoundException("Organisation", "id", orgId));
        mockMvc.perform(get("/api/admin/organisations/{id}", orgId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isNotFound());

        // Invalid status transition -> 400
        when(adminOrganisationService.approveOrganisation(eq(orgId), any()))
                .thenThrow(new InvalidOrganisationOperationException("Only PENDING organisations can be verified"));
        mockMvc.perform(patch("/api/admin/organisations/{id}/approve", orgId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        // Optimistic lock conflict -> 409
        when(adminOrganisationService.rejectOrganisation(eq(orgId), any()))
                .thenThrow(new OptimisticLockingFailureException("Concurrent decision"));
        mockMvc.perform(patch("/api/admin/organisations/{id}/reject", orgId)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Conflict test\"}"))
                .andExpect(status().isConflict());
    }
}
