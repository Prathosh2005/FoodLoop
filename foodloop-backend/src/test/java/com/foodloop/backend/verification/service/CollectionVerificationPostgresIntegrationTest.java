package com.foodloop.backend.verification.service;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.dto.PickupStatusReasonRequest;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.service.PickupPostgresTestSupport;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.verification.dto.CollectionVerificationResponse;
import com.foodloop.backend.verification.dto.GenerateVerificationTokenResponse;
import com.foodloop.backend.verification.dto.VerifyCollectionRequest;
import com.foodloop.backend.verification.entity.CollectionVerification;
import com.foodloop.backend.verification.entity.PickupVerificationToken;
import com.foodloop.backend.verification.entity.PickupVerificationTokenStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real PostgreSQL concurrency and security integration tests for Module 6 QR collection verification.
 * Targets {@code foodloop_test_db} when {@code -Dfoodloop.postgres.integration=true}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class CollectionVerificationPostgresIntegrationTest extends PickupPostgresTestSupport {

    @Test
    @DisplayName("1 & 2. Simultaneous scans of the same token allow exactly one completion and one CollectionVerification record")
    void concurrentScansOfSameTokenAllowExactlyOneSuccessAndSingleVerificationRecord() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        User providerUser = saveUser(verifiedProvider, "prov-scan@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser1 = saveUser(verifiedNgo, "ngo-scan1@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser2 = saveUser(verifiedNgo, "ngo-scan2@foodloop.local", UserRole.ORGANIZATION_MEMBER);

        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.FULLY_RESERVED, now, 8);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "20.00");
        Pickup pickup = savePickup(request, PickupStatus.IN_PROGRESS, now.plusHours(1));

        authenticateAs(providerUser);
        GenerateVerificationTokenResponse tokenResp = collectionVerificationService.generateVerificationToken(pickup.getId());
        SecurityContextHolder.clearContext();
        String rawToken = tokenResp.getVerificationToken();

        // Confirm raw token is never persisted in pickup_verification_tokens
        List<PickupVerificationToken> storedTokens = pickupVerificationTokenRepository.findByPickupId(pickup.getId());
        assertEquals(1, storedTokens.size());
        assertNotEquals(rawToken, storedTokens.get(0).getTokenHash());
        assertEquals(CollectionVerificationService.sha256Hex(rawToken), storedTokens.get(0).getTokenHash());

        inspector.reset();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> f1 = executor.submit(() -> scanTask(ngoUser1, rawToken, ready, start));
        Future<String> f2 = executor.submit(() -> scanTask(ngoUser2, rawToken, ready, start));
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();

        List<String> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        executor.shutdownNow();

        assertEquals(1, outcomes.stream().filter("COMPLETED"::equals).count(), "Outcomes: " + outcomes);
        assertEquals(1, outcomes.stream().filter("REJECTED"::equals).count(), "Outcomes: " + outcomes);

        Pickup completedPickup = pickupRepository.findById(pickup.getId()).orElseThrow();
        assertEquals(PickupStatus.COMPLETED, completedPickup.getStatus());
        assertNotNull(completedPickup.getActualCollectedAt());

        assertEquals(1L, collectionVerificationRepository.countByPickupId(pickup.getId()));
        CollectionVerification persistedVerification = collectionVerificationRepository.findByPickupId(pickup.getId()).orElseThrow();
        assertEquals(PickupVerificationTokenStatus.CONSUMED,
                pickupVerificationTokenRepository.findByPickupId(pickup.getId()).get(0).getStatus());
        assertEquals(completedPickup.getActualCollectedAt().withNano(0),
                persistedVerification.getVerifiedAt().withNano(0));

        // Unique constraint uk_collection_verifications_pickup blocks any manual duplicate insert at DB level
        PickupVerificationToken activeDuplicateToken = pickupVerificationTokenRepository.saveAndFlush(
                new PickupVerificationToken(completedPickup, providerUser, "b".repeat(64), now.plusMinutes(20))
        );
        assertThrows(DataIntegrityViolationException.class, () ->
                collectionVerificationRepository.saveAndFlush(new CollectionVerification(
                        completedPickup, activeDuplicateToken, ngoUser1, verifiedNgo, verifiedProvider, now
                ))
        );

        // Lock order verified: FoodDonation -> DonationRequest -> Pickup -> PickupVerificationToken
        inspector.assertCanonicalLockOrder(true, true);
    }

    private String scanTask(User user, String rawToken, CountDownLatch ready, CountDownLatch start) throws Exception {
        authenticateAs(user);
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            CollectionVerificationResponse response =
                    collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawToken));
            assertEquals(PickupStatus.COMPLETED, response.getPickupStatus());
            return "COMPLETED";
        } catch (InvalidPickupOperationException ex) {
            assertEquals(CollectionVerificationService.GENERIC_VERIFICATION_ERROR, ex.getMessage());
            return "REJECTED";
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("3. Token replacement racing with verification prevents invalidated token from completing pickup")
    void tokenReplacementRacingWithVerificationRejectsInvalidatedToken() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        User providerUser = saveUser(verifiedProvider, "prov-rep@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser = saveUser(verifiedNgo, "ngo-rep@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 8);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");
        Pickup pickup = savePickup(request, PickupStatus.IN_PROGRESS, now.plusHours(1));

        authenticateAs(providerUser);
        String firstToken = collectionVerificationService.generateVerificationToken(pickup.getId()).getVerificationToken();
        SecurityContextHolder.clearContext();

        CountDownLatch beforeDonationLock = new CountDownLatch(1);
        CountDownLatch replacementDone = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> verifyOldTokenFuture = executor.submit(() -> {
            inspector.armPauseBeforeLockOnTable(
                    Thread.currentThread(), "food_donations", beforeDonationLock, replacementDone
            );
            authenticateAs(ngoUser);
            try {
                collectionVerificationService.verifyCollection(new VerifyCollectionRequest(firstToken));
                return "UNEXPECTED_SUCCESS";
            } catch (InvalidPickupOperationException ex) {
                assertEquals(CollectionVerificationService.GENERIC_VERIFICATION_ERROR, ex.getMessage());
                return "REJECTED_REPLACED_TOKEN";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        assertTrue(beforeDonationLock.await(15, TimeUnit.SECONDS));

        Future<String> regenerateTokenFuture = executor.submit(() -> {
            authenticateAs(providerUser);
            try {
                return collectionVerificationService.generateVerificationToken(pickup.getId()).getVerificationToken();
            } finally {
                replacementDone.countDown();
                SecurityContextHolder.clearContext();
            }
        });

        String replacementToken = regenerateTokenFuture.get(15, TimeUnit.SECONDS);
        assertEquals("REJECTED_REPLACED_TOKEN", verifyOldTokenFuture.get(15, TimeUnit.SECONDS));
        executor.shutdownNow();

        assertEquals(PickupStatus.IN_PROGRESS, pickupRepository.findById(pickup.getId()).orElseThrow().getStatus());
        assertEquals(0L, collectionVerificationRepository.countByPickupId(pickup.getId()));

        // Only the replacement token succeeds
        authenticateAs(ngoUser);
        CollectionVerificationResponse completed =
                collectionVerificationService.verifyCollection(new VerifyCollectionRequest(replacementToken));
        SecurityContextHolder.clearContext();
        assertEquals(PickupStatus.COMPLETED, completed.getPickupStatus());
    }

    @Test
    @DisplayName("4, 5 & 6. Expired token fails; valid REST verification completes permanently and blocks cancel/fail/re-verify/regen")
    void expiredTokenFailsAndCompletedPickupBlocksAllPostCompletionMutations() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        User providerUser = saveUser(verifiedProvider, "prov-rest@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser = saveUser(verifiedNgo, "ngo-rest@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        Organisation otherNgo = saveOrganisation(
                "Other NGO PG6", OrganisationType.NGO, "other-ngo6@foodloop.local",
                "NGO-PG-66", OrganisationVerificationStatus.VERIFIED
        );
        String otherNgoJwt = createUserAndGenerateJwt(otherNgo, "other-ngo6-admin@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        String providerJwt = jwtService.generateToken(com.foodloop.backend.auth.security.CustomUserDetails.fromUser(providerUser));
        String ngoJwt = jwtService.generateToken(com.foodloop.backend.auth.security.CustomUserDetails.fromUser(ngoUser));

        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.FULLY_RESERVED, now, 8);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "20.00");
        Pickup pickup = savePickup(request, PickupStatus.IN_PROGRESS, now.plusHours(1));

        // Generate token T1 and expire it directly in PostgreSQL
        authenticateAs(providerUser);
        String expiredRawToken = collectionVerificationService.generateVerificationToken(pickup.getId()).getVerificationToken();
        SecurityContextHolder.clearContext();

        jdbcTemplate.update(
                "UPDATE pickup_verification_tokens SET expires_at = ? WHERE pickup_id = ?",
                Timestamp.valueOf(now.minusMinutes(5)),
                pickup.getId()
        );

        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .header("Authorization", "Bearer " + ngoJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyCollectionRequest(expiredRawToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(CollectionVerificationService.GENERIC_VERIFICATION_ERROR));

        assertEquals(PickupStatus.IN_PROGRESS, pickupRepository.findById(pickup.getId()).orElseThrow().getStatus());

        // Generate fresh token T2 via REST API
        String qrResponseJson = mockMvc.perform(post("/api/provider/pickups/{pickupId}/verification-qr", pickup.getId())
                        .header("Authorization", "Bearer " + providerJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.pickupStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.tokenHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String freshToken = objectMapper.readTree(qrResponseJson).path("data").path("verificationToken").asText();

        // Cross-org NGO gets generic 400 error without revealing pickup or token state
        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .header("Authorization", "Bearer " + otherNgoJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyCollectionRequest(freshToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(CollectionVerificationService.GENERIC_VERIFICATION_ERROR));

        // Owning NGO verifies via REST -> 200 COMPLETED
        mockMvc.perform(post("/api/ngo/pickups/verify-collection")
                        .header("Authorization", "Bearer " + ngoJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyCollectionRequest(freshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pickupStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.tokenConsumed").value(true))
                .andExpect(jsonPath("$.data.actualCollectedAt").isNotEmpty());

        Pickup completed = pickupRepository.findById(pickup.getId()).orElseThrow();
        assertEquals(PickupStatus.COMPLETED, completed.getStatus());
        assertNotNull(completed.getActualCollectedAt());
        assertEquals(1L, collectionVerificationRepository.countByPickupId(pickup.getId()));

        // Donation quantities and status preserved
        DonationRequest reloadedReq = donationRequestRepository.findById(request.getId()).orElseThrow();
        assertEquals(DonationRequestStatus.APPROVED, reloadedReq.getStatus());
        assertEquals(0, new BigDecimal("20.00").compareTo(reloadedReq.getRequestedQuantity()));
        assertEquals(DonationStatus.FULLY_RESERVED, foodDonationRepository.findById(donation.getId()).orElseThrow().getStatus());

        // Completed pickup cannot be cancelled, failed, re-verified, or have new QR token generated
        authenticateAs(ngoUser);
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.cancelPickup(pickup.getId(), new PickupStatusReasonRequest("Cancel after complete")));
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.failPickup(pickup.getId(), new PickupStatusReasonRequest("Fail after complete")));
        assertThrows(InvalidPickupOperationException.class,
                () -> collectionVerificationService.verifyCollection(new VerifyCollectionRequest(freshToken)));
        SecurityContextHolder.clearContext();

        authenticateAs(providerUser);
        assertThrows(InvalidPickupOperationException.class,
                () -> collectionVerificationService.generateVerificationToken(pickup.getId()));
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("7 (Module 6.1). Concurrent token generation serializes via locks, marks previous REPLACED, and only latest completes pickup")
    void concurrentTokenGenerationSerializesAndOnlyLatestTokenCompletesPickup() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        User providerUser1 = saveUser(verifiedProvider, "prov-gen1@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User providerUser2 = saveUser(verifiedProvider, "prov-gen2@foodloop.local", UserRole.ORGANIZATION_MEMBER);
        User ngoUser = saveUser(verifiedNgo, "ngo-gen@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 8);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");
        Pickup pickup = savePickup(request, PickupStatus.IN_PROGRESS, now.plusHours(1));

        inspector.reset();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> gen1 = executor.submit(() -> generateTokenTask(providerUser1, pickup.getId(), ready, start));
        Future<String> gen2 = executor.submit(() -> generateTokenTask(providerUser2, pickup.getId(), ready, start));
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();

        String rawToken1 = gen1.get(15, TimeUnit.SECONDS);
        String rawToken2 = gen2.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();
        assertNotEquals(rawToken1, rawToken2);

        List<PickupVerificationToken> tokens = pickupVerificationTokenRepository.findByPickupId(pickup.getId());
        assertEquals(2, tokens.size());
        assertEquals(1, tokens.stream().filter(t -> t.getStatus() == PickupVerificationTokenStatus.ACTIVE).count());
        assertEquals(1, tokens.stream().filter(t -> t.getStatus() == PickupVerificationTokenStatus.REPLACED).count());

        String activeHash = tokens.stream()
                .filter(t -> t.getStatus() == PickupVerificationTokenStatus.ACTIVE)
                .findFirst().orElseThrow().getTokenHash();
        String latestRawToken = CollectionVerificationService.sha256Hex(rawToken1).equals(activeHash) ? rawToken1 : rawToken2;
        String replacedRawToken = latestRawToken.equals(rawToken1) ? rawToken2 : rawToken1;

        inspector.assertCanonicalLockOrder(true, false);

        // Replaced token is rejected
        authenticateAs(ngoUser);
        assertThrows(InvalidPickupOperationException.class,
                () -> collectionVerificationService.verifyCollection(new VerifyCollectionRequest(replacedRawToken)));
        assertEquals(PickupStatus.IN_PROGRESS, pickupRepository.findById(pickup.getId()).orElseThrow().getStatus());
        assertEquals(0L, collectionVerificationRepository.countByPickupId(pickup.getId()));

        // Latest token succeeds cleanly and leaves exactly one CollectionVerification
        CollectionVerificationResponse completed =
                collectionVerificationService.verifyCollection(new VerifyCollectionRequest(latestRawToken));
        SecurityContextHolder.clearContext();

        assertEquals(PickupStatus.COMPLETED, completed.getPickupStatus());
        assertEquals(1L, collectionVerificationRepository.countByPickupId(pickup.getId()));
    }

    private String generateTokenTask(User provider, java.util.UUID pickupId, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        authenticateAs(provider);
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            return collectionVerificationService.generateVerificationToken(pickupId).getVerificationToken();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("8 (Module 6.1). CollectionVerification insert failure rolls back token consumption and pickup completion atomically")
    void verificationInsertFailureRollsBackTokenAndPickupAtomically() {
        LocalDateTime now = LocalDateTime.now();
        User providerUser = saveUser(verifiedProvider, "prov-rb@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser = saveUser(verifiedNgo, "ngo-rb@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 8);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");
        Pickup pickup = savePickup(request, PickupStatus.IN_PROGRESS, now.plusHours(1));

        authenticateAs(providerUser);
        String rawToken = collectionVerificationService.generateVerificationToken(pickup.getId()).getVerificationToken();
        SecurityContextHolder.clearContext();

        // Fail inside the exact transaction when Hibernate flushes INSERT INTO collection_verifications
        // AFTER token consumption and pickup completion updates have flushed
        inspector.reset();
        inspector.armFailureOnInsertInto(
                Thread.currentThread(),
                "collection_verifications",
                new DataIntegrityViolationException("Simulated collection_verifications insert failure")
        );

        authenticateAs(ngoUser);
        assertThrows(DataIntegrityViolationException.class,
                () -> collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        inspector.reset();

        // Assert PostgreSQL rolled back token consumption, pickup completion, and verification insertion atomically
        Pickup rolledBackPickup = pickupRepository.findById(pickup.getId()).orElseThrow();
        assertEquals(PickupStatus.IN_PROGRESS, rolledBackPickup.getStatus());
        assertNull(rolledBackPickup.getActualCollectedAt());

        List<PickupVerificationToken> tokensAfterRollback = pickupVerificationTokenRepository.findByPickupId(pickup.getId());
        assertEquals(1, tokensAfterRollback.size());
        assertEquals(PickupVerificationTokenStatus.ACTIVE, tokensAfterRollback.get(0).getStatus());
        assertNull(tokensAfterRollback.get(0).getConsumedAt());
        assertEquals(0L, collectionVerificationRepository.countByPickupId(pickup.getId()));

        // Same valid token succeeds on subsequent attempt after rollback
        CollectionVerificationResponse response =
                collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawToken));
        SecurityContextHolder.clearContext();

        assertEquals(PickupStatus.COMPLETED, response.getPickupStatus());
        assertNotNull(pickupRepository.findById(pickup.getId()).orElseThrow().getActualCollectedAt());
        assertEquals(1L, collectionVerificationRepository.countByPickupId(pickup.getId()));
    }

    @Test
    @DisplayName("9 (Module 6.1). PostgreSQL schema has exactly one unique constraint per @OneToOne column and rejects deactivated DB users")
    void schemaHasSingleUniqueConstraintPerAssociationAndRejectsStaleInactiveUser() {
        assertTargetDatabaseIsPgTest();

        Integer pickupUniqueConstraints = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint c " +
                "JOIN pg_class t ON c.conrelid = t.oid " +
                "JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = ANY(c.conkey) " +
                "WHERE t.relname = 'collection_verifications' AND c.contype = 'u' AND a.attname = 'pickup_id'",
                Integer.class
        );
        Integer tokenUniqueConstraints = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint c " +
                "JOIN pg_class t ON c.conrelid = t.oid " +
                "JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = ANY(c.conkey) " +
                "WHERE t.relname = 'collection_verifications' AND c.contype = 'u' AND a.attname = 'verification_token_id'",
                Integer.class
        );
        assertEquals(1, pickupUniqueConstraints, "Expected exactly 1 unique constraint on collection_verifications.pickup_id");
        assertEquals(1, tokenUniqueConstraints, "Expected exactly 1 unique constraint on collection_verifications.verification_token_id");

        // Also verify DB-level user status change blocks service calls even with pre-built ACTIVE CustomUserDetails
        LocalDateTime now = LocalDateTime.now();
        User providerUser = saveUser(verifiedProvider, "prov-userchk@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser = saveUser(verifiedNgo, "ngo-userchk@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 8);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");
        Pickup pickup = savePickup(request, PickupStatus.IN_PROGRESS, now.plusHours(1));

        authenticateAs(providerUser);
        String rawToken = collectionVerificationService.generateVerificationToken(pickup.getId()).getVerificationToken();
        SecurityContextHolder.clearContext();

        // Build stale ACTIVE principal before locking NGO user in PostgreSQL
        authenticateAs(ngoUser);
        ngoUser.setStatus(UserStatus.LOCKED);
        userRepository.saveAndFlush(ngoUser);
        assertThrows(LockedException.class,
                () -> collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));

        ngoUser.setStatus(UserStatus.INACTIVE);
        userRepository.saveAndFlush(ngoUser);
        assertThrows(DisabledException.class,
                () -> collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        SecurityContextHolder.clearContext();
    }
}
