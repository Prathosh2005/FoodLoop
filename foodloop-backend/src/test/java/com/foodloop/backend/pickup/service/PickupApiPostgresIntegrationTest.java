package com.foodloop.backend.pickup.service;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.dto.PickupStatusReasonRequest;
import com.foodloop.backend.pickup.dto.ReschedulePickupRequest;
import com.foodloop.backend.pickup.dto.SchedulePickupRequest;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.user.entity.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * PostgreSQL-backed REST, JWT security, ownership, verification, pagination, and HTTP 409
 * optimistic-lock mapping integration tests targeting {@code foodloop_test_db}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class PickupApiPostgresIntegrationTest extends PickupPostgresTestSupport {

    @Test
    @DisplayName("Full REST pickup lifecycle, status pagination, cross-org 404 isolation, and null actualCollectedAt in PostgreSQL")
    void fullPickupRestLifecycleOwnershipAndPaginationAgainstPostgres() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 12);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");

        Organisation otherNgo = saveOrganisation(
                "Other NGO PG", OrganisationType.NGO, "other-ngo@foodloop.local",
                "NGO-PG-OTHER", OrganisationVerificationStatus.VERIFIED
        );
        Organisation otherProvider = saveOrganisation(
                "Other Provider PG", OrganisationType.PROVIDER, "other-prov@foodloop.local",
                "PROV-PG-OTHER", OrganisationVerificationStatus.VERIFIED
        );

        String ngoJwt = createUserAndGenerateJwt(verifiedNgo, "ngo-admin@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        String providerJwt = createUserAndGenerateJwt(verifiedProvider, "prov-admin@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        String otherNgoJwt = createUserAndGenerateJwt(otherNgo, "other-ngo-admin@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        String otherProviderJwt = createUserAndGenerateJwt(otherProvider, "other-prov-admin@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        // 1. NGO schedules pickup -> 201 Created
        SchedulePickupRequest schedulePayload = new SchedulePickupRequest(
                now.plusHours(3), "100 Test Street", "Back gate"
        );
        MvcResult createResult = mockMvc.perform(post("/api/ngo/requests/{requestId}/pickup", request.getId())
                        .header("Authorization", "Bearer " + ngoJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(schedulePayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"))
                .andReturn();

        String pickupIdStr = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data").path("id").asText();
        UUID pickupId = UUID.fromString(pickupIdStr);

        // 2. Provider sees SCHEDULED pickup in filtered paginated listing; non-owner sees empty page
        mockMvc.perform(get("/api/provider/pickups/my")
                        .param("status", "SCHEDULED")
                        .param("page", "0")
                        .param("size", "10")
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(pickupIdStr));

        mockMvc.perform(get("/api/ngo/pickups/my")
                        .header("Authorization", "Bearer " + otherNgoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // 3. Cross-organisation detail & actions return 404
        mockMvc.perform(get("/api/pickups/{pickupId}", pickupId)
                        .header("Authorization", "Bearer " + otherNgoJwt))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/pickups/{pickupId}/cancel", pickupId)
                        .header("Authorization", "Bearer " + otherNgoJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PickupStatusReasonRequest("Unauthorized"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/pickups/{pickupId}/confirm", pickupId)
                        .header("Authorization", "Bearer " + otherProviderJwt))
                .andExpect(status().isNotFound());

        // 4. Provider confirms -> CONFIRMED
        mockMvc.perform(patch("/api/pickups/{pickupId}/confirm", pickupId)
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        // 5. NGO reschedules -> returns to SCHEDULED; start is rejected until provider reconfirms
        mockMvc.perform(patch("/api/pickups/{pickupId}/reschedule", pickupId)
                        .header("Authorization", "Bearer " + ngoJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReschedulePickupRequest(now.plusHours(5), "Traffic delay"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));

        mockMvc.perform(patch("/api/pickups/{pickupId}/start", pickupId)
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isBadRequest());

        // 6. Provider reconfirms -> NGO starts -> IN_PROGRESS
        mockMvc.perform(patch("/api/pickups/{pickupId}/confirm", pickupId)
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(patch("/api/pickups/{pickupId}/start", pickupId)
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        // 7. NGO status-filtered listing finds IN_PROGRESS pickup
        mockMvc.perform(get("/api/ngo/pickups/my")
                        .param("status", "IN_PROGRESS")
                        .param("page", "0")
                        .param("size", "10")
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].status").value("IN_PROGRESS"));

        Pickup persisted = pickupRepository.findById(pickupId).orElseThrow();
        assertEquals(PickupStatus.IN_PROGRESS, persisted.getStatus());
        assertNull(persisted.getActualCollectedAt(), "Module 5 must keep actualCollectedAt null");
    }

    @Test
    @DisplayName("Live PostgreSQL organisation suspension immediately blocks caller (403) and counterparty (400) despite VERIFIED JWT")
    void liveOrganisationSuspensionBlocksOperationsDespiteVerifiedJwtClaim() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 10);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "8.00");
        Pickup pickup = savePickup(request, PickupStatus.SCHEDULED, now.plusHours(3));

        String ngoJwtWithVerifiedClaim = createUserAndGenerateJwt(
                verifiedNgo, "ngo-live@foodloop.local", UserRole.ORGANIZATION_ADMIN
        );
        String providerJwt = createUserAndGenerateJwt(
                verifiedProvider, "prov-live@foodloop.local", UserRole.ORGANIZATION_ADMIN
        );

        // Suspend NGO directly in PostgreSQL after JWT was issued
        jdbcTemplate.update(
                "UPDATE organisations SET verification_status = 'SUSPENDED' WHERE id = ?",
                verifiedNgo.getId()
        );

        mockMvc.perform(get("/api/pickups/{pickupId}", pickup.getId())
                        .header("Authorization", "Bearer " + ngoJwtWithVerifiedClaim))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/pickups/{pickupId}/confirm", pickup.getId())
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Scenario G (HTTP layer): PostgreSQL ObjectOptimisticLockingFailureException propagates as HTTP 409 without retry")
    void optimisticLockFailureAgainstPostgresPropagatesAsHttp409() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 10);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");
        Pickup pickup = savePickup(request, PickupStatus.SCHEDULED, now.plusHours(3));
        assertEquals(0L, pickup.getVersion());

        String ngoJwt = createUserAndGenerateJwt(verifiedNgo, "ngo-opt@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        mockMvc.perform(post("/api/test-only/pickups/{pickupId}/stale-update", pickup.getId())
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        Pickup reloaded = pickupRepository.findById(pickup.getId()).orElseThrow();
        assertEquals(1L, reloaded.getVersion());
        assertEquals("Committed newer state", reloaded.getStatusReason());
    }
}
