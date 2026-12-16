package com.foodloop.backend.donation.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.donation.dto.CreateFoodDonationRequest;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.dto.UpdateFoodDonationRequest;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.exception.InvalidDonationOperationException;
import com.foodloop.backend.donation.service.FoodDonationService;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FoodDonationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class FoodDonationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FoodDonationService foodDonationService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private static final String VALID_DONATION_JSON = """
            {
                "title": "Artisan Bread Assortment",
                "description": "Fresh unsold loaves",
                "foodCategory": "BAKERY",
                "quantity": 12.50,
                "quantityUnit": "KG",
                "preparedAt": "2026-12-03T10:00:00",
                "availableUntil": "2026-12-03T18:00:00",
                "storageInstructions": "Store in dry place",
                "allergenInformation": "Contains gluten",
                "foodSafetyConfirmed": true,
                "pickupAddress": "123 Bakery Lane"
            }
            """;

    private static final String INVALID_QUANTITY_JSON = """
            {
                "title": "Artisan Bread Assortment",
                "description": "Fresh unsold loaves",
                "foodCategory": "BAKERY",
                "quantity": 0,
                "quantityUnit": "KG",
                "preparedAt": "2026-12-03T10:00:00",
                "availableUntil": "2026-12-03T18:00:00",
                "foodSafetyConfirmed": true,
                "pickupAddress": "123 Bakery Lane"
            }
            """;

    private String mockValidJwtForUser(UUID orgId, OrganisationVerificationStatus orgStatus) {
        return mockValidJwtForUser("valid.jwt.token", orgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, orgStatus);
    }

    private String mockValidJwtForUser(
            String token,
            UUID orgId,
            UserRole role,
            UserStatus userStatus,
            OrganisationVerificationStatus orgStatus
    ) {
        String email = role.name().toLowerCase() + "-" + userStatus.name().toLowerCase() + "@example.com";
        CustomUserDetails userDetails = new CustomUserDetails(
                UUID.randomUUID(),
                email,
                "encoded-pwd",
                role,
                userStatus,
                orgId,
                orgId != null ? "Test Org" : null,
                orgStatus,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(userDetails);
        when(jwtService.isTokenValid(token, userDetails)).thenReturn(true);
        return token;
    }

    private FoodDonationResponse sampleResponse(UUID donationId, UUID orgId, DonationStatus status) {
        return new FoodDonationResponse(
                donationId,
                "Artisan Bread Assortment",
                "Fresh unsold loaves",
                FoodCategory.BAKERY,
                new BigDecimal("12.50"),
                QuantityUnit.KG,
                LocalDateTime.of(2026, 12, 3, 10, 0),
                LocalDateTime.of(2026, 12, 3, 18, 0),
                "Store in dry place",
                "Contains gluten",
                true,
                "123 Bakery Lane",
                status,
                orgId,
                "City Bakery",
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("Unauthenticated requests to donation endpoints should return 401 Unauthorized")
    void unauthenticatedRequestsShouldReturn401() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(post("/api/donations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/donations/my"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/donations/" + id))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/donations/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/donations/" + id + "/publish"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/donations/" + id + "/cancel"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/donations should return 201 Created for valid request")
    void shouldCreateDonation() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.createDonation(any(CreateFoodDonationRequest.class)))
                .thenReturn(sampleResponse(donationId, orgId, DonationStatus.DRAFT));

        mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Donation created successfully"))
                .andExpect(jsonPath("$.data.id").value(donationId.toString()))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.providerOrganisationId").value(orgId.toString()));
    }

    @Test
    @DisplayName("POST /api/donations should return 400 Bad Request on invalid quantity")
    void shouldRejectInvalidQuantity() throws Exception {
        UUID orgId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INVALID_QUANTITY_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data.quantity").exists());
    }

    @Test
    @DisplayName("POST /api/donations should return 403 Forbidden when NGO user attempts to create donation")
    void shouldReturn403ForNgoUser() throws Exception {
        UUID orgId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.createDonation(any(CreateFoodDonationRequest.class)))
                .thenThrow(new AccessDeniedException("Only PROVIDER organisations can manage food donations"));

        mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    @DisplayName("GET /api/donations/my should return 200 OK with organisation donations")
    void shouldGetMyDonations() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.getMyDonations())
                .thenReturn(List.of(sampleResponse(donationId, orgId, DonationStatus.DRAFT)));

        mockMvc.perform(get("/api/donations/my")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value(donationId.toString()))
                .andExpect(jsonPath("$.data[0].providerOrganisationId").value(orgId.toString()));
    }

    @Test
    @DisplayName("GET /api/donations/{id} should return 200 OK for owned donation and 404 for missing")
    void shouldGetDonationByIdOrReturn404() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.getDonationById(donationId))
                .thenReturn(sampleResponse(donationId, orgId, DonationStatus.DRAFT));
        when(foodDonationService.getDonationById(missingId))
                .thenThrow(new FoodDonationNotFoundException(missingId));

        mockMvc.perform(get("/api/donations/" + donationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(donationId.toString()));

        mockMvc.perform(get("/api/donations/" + missingId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("PUT /api/donations/{id} should return 200 OK for DRAFT donation and 400 for non-DRAFT")
    void shouldUpdateDraftDonation() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();
        UUID publishedId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.updateDonation(eq(draftId), any(UpdateFoodDonationRequest.class)))
                .thenReturn(sampleResponse(draftId, orgId, DonationStatus.DRAFT));
        when(foodDonationService.updateDonation(eq(publishedId), any(UpdateFoodDonationRequest.class)))
                .thenThrow(new InvalidDonationOperationException("Only DRAFT donations can be edited."));

        mockMvc.perform(put("/api/donations/" + draftId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(draftId.toString()));

        mockMvc.perform(put("/api/donations/" + publishedId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("PATCH /api/donations/{id}/publish should return 200 OK when published, 403 when unverified, 400 on business rule error")
    void shouldPublishDonationAndHandleRestrictions() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID okId = UUID.randomUUID();
        UUID unverifiedId = UUID.randomUUID();
        UUID unsafeId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.publishDonation(okId))
                .thenReturn(sampleResponse(okId, orgId, DonationStatus.AVAILABLE));
        when(foodDonationService.publishDonation(unverifiedId))
                .thenThrow(new AccessDeniedException("Organisation is not verified"));
        when(foodDonationService.publishDonation(unsafeId))
                .thenThrow(new InvalidDonationOperationException("Cannot publish donation without confirmed food safety"));

        mockMvc.perform(patch("/api/donations/" + okId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"));

        mockMvc.perform(patch("/api/donations/" + unverifiedId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(patch("/api/donations/" + unsafeId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("PATCH /api/donations/{id}/cancel should return 200 OK when cancelled and 400 on invalid transition")
    void shouldCancelDonation() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID okId = UUID.randomUUID();
        UUID completedId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.cancelDonation(okId))
                .thenReturn(sampleResponse(okId, orgId, DonationStatus.CANCELLED));
        when(foodDonationService.cancelDonation(completedId))
                .thenThrow(new InvalidDonationOperationException("Invalid donation status transition from COMPLETED to CANCELLED"));

        mockMvc.perform(patch("/api/donations/" + okId + "/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(patch("/api/donations/" + completedId + "/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("Concurrent modification conflict should return 409 Conflict")
    void shouldReturn409OnOptimisticLockingFailure() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.updateDonation(eq(donationId), any(UpdateFoodDonationRequest.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException("FoodDonation", donationId));
        when(foodDonationService.publishDonation(donationId))
                .thenThrow(new ObjectOptimisticLockingFailureException("FoodDonation", donationId));
        when(foodDonationService.cancelDonation(donationId))
                .thenThrow(new ObjectOptimisticLockingFailureException("FoodDonation", donationId));

        mockMvc.perform(put("/api/donations/" + donationId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(patch("/api/donations/" + donationId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(patch("/api/donations/" + donationId + "/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("INACTIVE and LOCKED accounts with valid unexpired JWTs should be rejected with 401 Unauthorized")
    void shouldRejectInactiveAndLockedAccountsWithValidJwt() throws Exception {
        UUID orgId = UUID.randomUUID();
        String inactiveToken = mockValidJwtForUser(
                "inactive.jwt.token",
                orgId,
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.INACTIVE,
                OrganisationVerificationStatus.VERIFIED
        );
        String lockedToken = mockValidJwtForUser(
                "locked.jwt.token",
                orgId,
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.LOCKED,
                OrganisationVerificationStatus.VERIFIED
        );

        mockMvc.perform(get("/api/donations/my")
                        .header("Authorization", "Bearer " + inactiveToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + lockedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        verify(foodDonationService, never()).getMyDonations();
        verify(foodDonationService, never()).createDonation(any());
    }

    @Test
    @DisplayName("PLATFORM_ADMIN attempting provider donation operations should receive 403 Forbidden")
    void shouldReturn403ForPlatformAdmin() throws Exception {
        String adminToken = mockValidJwtForUser(
                "admin.jwt.token",
                null,
                UserRole.PLATFORM_ADMIN,
                UserStatus.ACTIVE,
                null
        );

        when(foodDonationService.createDonation(any(CreateFoodDonationRequest.class)))
                .thenThrow(new AccessDeniedException("PLATFORM_ADMIN accounts cannot perform provider donation operations"));

        mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DONATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("PATCH /api/donations/{id}/cancel should return 409 Conflict when blocking pickup exists")
    void shouldReturn409WhenCancellingDonationWithBlockingPickup() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        String token = mockValidJwtForUser(orgId, OrganisationVerificationStatus.VERIFIED);

        when(foodDonationService.cancelDonation(donationId))
                .thenThrow(new PickupConflictException("Cannot cancel donation while an active or completed pickup exists"));

        mockMvc.perform(patch("/api/donations/" + donationId + "/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }
}
