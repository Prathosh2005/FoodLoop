package com.foodloop.backend.organization.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.notification.entity.Notification;
import com.foodloop.backend.notification.entity.NotificationRelatedEntityType;
import com.foodloop.backend.notification.entity.NotificationType;
import com.foodloop.backend.organization.dto.AdminOrganisationDecisionNoteRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationDetailResponse;
import com.foodloop.backend.organization.dto.AdminOrganisationReasonRequest;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.exception.InvalidOrganisationOperationException;
import com.foodloop.backend.pickup.service.PickupPostgresTestSupport;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real PostgreSQL integration tests for PLATFORM_ADMIN organisation verification,
 * specifications, @Version concurrency, transactional notifications, and /api/auth/me reflection
 * against {@code foodloop_test_db}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class AdminOrganisationPostgresIntegrationTest extends PickupPostgresTestSupport {

    @Autowired
    private AdminOrganisationService adminOrganisationService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User createAdminUser(String email, UserStatus status) {
        return userRepository.saveAndFlush(new User(
                "Platform",
                "Admin",
                email,
                passwordEncoder.encode("StrongAdminPass123!"),
                "555-9000",
                UserRole.PLATFORM_ADMIN,
                status,
                null
        ));
    }

    private User createOrgUser(Organisation org, String email, UserRole role, UserStatus status) {
        return userRepository.saveAndFlush(new User(
                "Org",
                role == UserRole.ORGANIZATION_ADMIN ? "Admin" : "Member",
                email,
                passwordEncoder.encode("StrongOrgPass123!"),
                "555-8000",
                role,
                status,
                org
        ));
    }

    private void authenticateUser(User user) {
        CustomUserDetails details = CustomUserDetails.fromUser(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    @Test
    @DisplayName("Admin REST listing filters, sorting, approval/rejection persistence, /api/auth/me, and operational enforcement")
    void adminApprovalAndRejectionReflectInAuthMeAndOperationalEndpoints() throws Exception {
        User admin = createAdminUser("admin1-pg@foodloop.local", UserStatus.ACTIVE);
        String adminJwt = jwtService.generateToken(CustomUserDetails.fromUser(admin));

        Organisation pendingProvider = saveOrganisation(
                "Alpha Catering", OrganisationType.PROVIDER, "alpha@catering.local",
                "REG-ALPHA-101", OrganisationVerificationStatus.PENDING
        );
        Organisation pendingNgo = saveOrganisation(
                "Beta Shelter", OrganisationType.NGO, "beta@shelter.local",
                "REG-BETA-202", OrganisationVerificationStatus.PENDING
        );

        User providerAdmin = createOrgUser(pendingProvider, "prov-alpha@catering.local", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        User providerMember = createOrgUser(pendingProvider, "prov-staff@catering.local", UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE);
        createOrgUser(pendingProvider, "prov-inactive@catering.local", UserRole.ORGANIZATION_MEMBER, UserStatus.INACTIVE);
        User ngoAdmin = createOrgUser(pendingNgo, "ngo-beta@shelter.local", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        String providerJwt = jwtService.generateToken(CustomUserDetails.fromUser(providerAdmin));
        String ngoJwt = jwtService.generateToken(CustomUserDetails.fromUser(ngoAdmin));

        FoodDonation draftDonation = saveDonation(pendingProvider, DonationStatus.DRAFT, LocalDateTime.now(), 6);

        // Before verification: both organisations are blocked (403) from operational endpoints
        mockMvc.perform(patch("/api/donations/{id}/publish", draftDonation.getId())
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isForbidden());

        // Non-admin user receives 403 on /api/admin/organisations/**
        mockMvc.perform(get("/api/admin/organisations")
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isForbidden());

        // Admin filters by PENDING + keyword across name/email/registration number; confirm list query does not join users
        inspector.reset();
        mockMvc.perform(get("/api/admin/organisations")
                        .param("status", "PENDING")
                        .param("keyword", "REG-BETA")
                        .param("sortBy", "name")
                        .param("sortDir", "ASC")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].id").value(pendingNgo.getId().toString()))
                .andExpect(jsonPath("$.data.content[0].verificationStatus").value("PENDING"));

        boolean joinedUsersInList = inspector.getStatements().stream()
                .map(sql -> sql.toLowerCase(Locale.ROOT))
                .anyMatch(sql -> sql.contains("from organisations") && sql.contains("join users"));
        assertFalse(joinedUsersInList, "Admin list endpoint must not fetch User entities");

        // Admin approves Provider -> VERIFIED, sets audit fields, creates notifications, unlocks publish
        mockMvc.perform(patch("/api/admin/organisations/{id}/approve", pendingProvider.getId())
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNote\":\"Food hygiene certificate validated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.verifiedAt").exists())
                .andExpect(jsonPath("$.data.reviewedAt").exists())
                .andExpect(jsonPath("$.data.reviewedByUserId").value(admin.getId().toString()))
                .andExpect(jsonPath("$.data.reviewedByEmail").value("admin1-pg@foodloop.local"))
                .andExpect(jsonPath("$.data.reviewReason").value("Food hygiene certificate validated"));

        // Admin rejects NGO -> REJECTED with reason, verifiedAt stays null
        mockMvc.perform(patch("/api/admin/organisations/{id}/reject", pendingNgo.getId())
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Missing charity registration proof\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.data.verifiedAt").doesNotExist())
                .andExpect(jsonPath("$.data.reviewReason").value("Missing charity registration proof"));

        // Existing JWT calls /api/auth/me -> sees fresh DB status + reviewReason, NEVER reviewedBy*
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organisationVerificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.reviewReason").value("Food hygiene certificate validated"))
                .andExpect(jsonPath("$.data.reviewedByUserId").doesNotExist())
                .andExpect(jsonPath("$.data.reviewedByEmail").doesNotExist());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organisationVerificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.data.reviewReason").value("Missing charity registration proof"))
                .andExpect(jsonPath("$.data.reviewedByUserId").doesNotExist());

        // Approved provider can now publish donation; rejected NGO remains blocked (403)
        mockMvc.perform(patch("/api/donations/{id}/publish", draftDonation.getId())
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"));
        mockMvc.perform(get("/api/ngo/donations")
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isForbidden());

        // Notifications targeted only active org admin + active member (not INACTIVE member or admin)
        List<Notification> providerAdminNotifs = notificationRepository.findByRecipientId(
                providerAdmin.getId(), PageRequest.of(0, 10, Sort.by("createdAt"))
        ).getContent();
        List<Notification> providerMemberNotifs = notificationRepository.findByRecipientId(
                providerMember.getId(), PageRequest.of(0, 10, Sort.by("createdAt"))
        ).getContent();
        assertEquals(1, providerAdminNotifs.size());
        assertEquals(1, providerMemberNotifs.size());
        assertEquals(NotificationType.ORGANISATION_VERIFIED, providerAdminNotifs.get(0).getType());
        assertEquals(NotificationRelatedEntityType.ORGANISATION, providerAdminNotifs.get(0).getRelatedEntityType());
        assertEquals(pendingProvider.getId(), providerAdminNotifs.get(0).getRelatedEntityId());

        List<Notification> ngoNotifs = notificationRepository.findByRecipientId(
                ngoAdmin.getId(), PageRequest.of(0, 10, Sort.by("createdAt"))
        ).getContent();
        assertEquals(1, ngoNotifs.size());
        assertEquals(NotificationType.ORGANISATION_REJECTED, ngoNotifs.get(0).getType());
        assertTrue(ngoNotifs.get(0).getMessage().contains("Missing charity registration proof"));

        assertEquals(0, notificationRepository.findByRecipientId(admin.getId(), PageRequest.of(0, 10)).getTotalElements());

        // Re-decision (REJECTED -> VERIFIED) fails cleanly
        mockMvc.perform(patch("/api/admin/organisations/{id}/approve", pendingNgo.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        // Locking admin in DB immediately rejects subsequent admin requests
        jdbcTemplate.update("UPDATE users SET status = 'LOCKED' WHERE id = ?", admin.getId());
        mockMvc.perform(get("/api/admin/organisations")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Concurrent admin approve vs reject on PostgreSQL uses @Version and prevents overwriting decision")
    void concurrentAdminDecisionsPreventSilentOverwrite() throws Exception {
        User admin1 = createAdminUser("conc-admin1@foodloop.local", UserStatus.ACTIVE);
        User admin2 = createAdminUser("conc-admin2@foodloop.local", UserStatus.ACTIVE);

        Organisation pendingOrg = saveOrganisation(
                "Concurrent Review Org", OrganisationType.NGO, "conc-org@foodloop.local",
                "REG-CONC-500", OrganisationVerificationStatus.PENDING
        );

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<String> approveTask = () -> {
            authenticateUser(admin1);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                AdminOrganisationDetailResponse res = adminOrganisationService.approveOrganisation(
                        pendingOrg.getId(),
                        new AdminOrganisationDecisionNoteRequest("Approved first")
                );
                return "SUCCESS:" + res.getVerificationStatus();
            } catch (OptimisticLockingFailureException | InvalidOrganisationOperationException ex) {
                return "CONFLICT";
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Callable<String> rejectTask = () -> {
            authenticateUser(admin2);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                AdminOrganisationDetailResponse res = adminOrganisationService.rejectOrganisation(
                        pendingOrg.getId(),
                        new AdminOrganisationReasonRequest("Rejected competing")
                );
                return "SUCCESS:" + res.getVerificationStatus();
            } catch (OptimisticLockingFailureException | InvalidOrganisationOperationException ex) {
                return "CONFLICT";
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<String> f1 = executor.submit(approveTask);
        Future<String> f2 = executor.submit(rejectTask);
        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        List<String> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        executor.shutdownNow();

        assertEquals(1, outcomes.stream().filter(s -> s.startsWith("SUCCESS:")).count(), outcomes.toString());
        assertEquals(1, outcomes.stream().filter("CONFLICT"::equals).count(), outcomes.toString());

        Organisation finalOrg = organisationRepository.findByIdWithReviewer(pendingOrg.getId()).orElseThrow();
        assertNotEquals(OrganisationVerificationStatus.PENDING, finalOrg.getVerificationStatus());
        assertEquals(1L, finalOrg.getVersion());
        assertNotNull(finalOrg.getReviewedBy());
        if (finalOrg.getVerificationStatus() == OrganisationVerificationStatus.VERIFIED) {
            assertEquals("Approved first", finalOrg.getReviewReason());
            assertEquals(admin1.getId(), finalOrg.getReviewedBy().getId());
        } else {
            assertEquals("Rejected competing", finalOrg.getReviewReason());
            assertEquals(admin2.getId(), finalOrg.getReviewedBy().getId());
        }
    }

    @Test
    @DisplayName("Notification failure rolls back organisation approval transaction atomically in PostgreSQL")
    void notificationFailureRollsBackVerificationDecision() {
        User admin = createAdminUser("rb-admin@foodloop.local", UserStatus.ACTIVE);
        Organisation pendingOrg = saveOrganisation(
                "Rollback Org", OrganisationType.PROVIDER, "rb-org@foodloop.local",
                "REG-RB-900", OrganisationVerificationStatus.PENDING
        );
        createOrgUser(pendingOrg, "rb-user@foodloop.local", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        inspector.reset();
        inspector.armFailureOnInsertInto(
                Thread.currentThread(), "notifications", new DataIntegrityViolationException("Simulated notification DB failure")
        );
        authenticateUser(admin);
        try {
            assertThrows(DataIntegrityViolationException.class, () ->
                    adminOrganisationService.approveOrganisation(
                            pendingOrg.getId(),
                            new AdminOrganisationDecisionNoteRequest("Should rollback")
                    ));
        } finally {
            inspector.reset();
            SecurityContextHolder.clearContext();
        }

        Organisation reloaded = organisationRepository.findByIdWithReviewer(pendingOrg.getId()).orElseThrow();
        assertEquals(OrganisationVerificationStatus.PENDING, reloaded.getVerificationStatus());
        assertNull(reloaded.getVerifiedAt());
        assertNull(reloaded.getReviewedAt());
        assertNull(reloaded.getReviewedBy());
        assertNull(reloaded.getReviewReason());
        assertEquals(0L, notificationRepository.count());
    }
}
