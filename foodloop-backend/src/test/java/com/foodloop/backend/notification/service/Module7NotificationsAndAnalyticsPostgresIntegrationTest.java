package com.foodloop.backend.notification.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.notification.entity.Notification;
import com.foodloop.backend.notification.entity.NotificationType;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.dto.PickupStatusReasonRequest;
import com.foodloop.backend.pickup.dto.ReschedulePickupRequest;
import com.foodloop.backend.pickup.dto.SchedulePickupRequest;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.service.PickupPostgresTestSupport;
import com.foodloop.backend.request.dto.CreateDonationRequest;
import com.foodloop.backend.request.dto.RejectDonationRequest;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.service.DonationRequestService;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.verification.dto.VerifyCollectionRequest;
import com.foodloop.backend.verification.entity.CollectionVerification;
import com.foodloop.backend.verification.entity.PickupVerificationToken;
import com.foodloop.backend.verification.entity.PickupVerificationTokenStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real PostgreSQL integration tests for Module 7 (In-App Notifications and Impact Analytics)
 * targeting {@code foodloop_test_db} when {@code -Dfoodloop.postgres.integration=true}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class Module7NotificationsAndAnalyticsPostgresIntegrationTest extends PickupPostgresTestSupport {

    @Autowired
    private DonationRequestService donationRequestService;

    @Test
    @DisplayName("Notifications persist for all 11 events with active-only recipient scoping, read-state APIs, and cross-user 404")
    void workflowNotificationsAndInboxApisOperateCorrectlyInPostgres() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        User provActive = saveUser(verifiedProvider, "prov-act@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User provLocked = userRepository.saveAndFlush(new User(
                "Locked", "Prov", "prov-lock@foodloop.local", "$2a$10$hash",
                "123", UserRole.ORGANIZATION_MEMBER, UserStatus.LOCKED, verifiedProvider
        ));
        User ngoActive = saveUser(verifiedNgo, "ngo-act@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoInactive = userRepository.saveAndFlush(new User(
                "Inact", "Ngo", "ngo-inact@foodloop.local", "$2a$10$hash",
                "123", UserRole.ORGANIZATION_MEMBER, UserStatus.INACTIVE, verifiedNgo
        ));
        User admin = saveUser(null, "sysadmin@foodloop.local", UserRole.PLATFORM_ADMIN);
        Organisation unrelatedNgo = saveOrganisation(
                "Unrelated NGO M7", OrganisationType.NGO, "unrel-ngo@foodloop.local",
                "NGO-M7-UNREL", OrganisationVerificationStatus.VERIFIED
        );
        User unrelatedUser = saveUser(unrelatedNgo, "unrel-user@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 12);

        // 1. DONATION_REQUEST_CREATED -> provider
        authenticateAs(ngoActive);
        UUID cancelledReqId = donationRequestService.submitDonationRequest(
                donation.getId(), new CreateDonationRequest(new BigDecimal("2.00"), QuantityUnit.KG, "Req 1")
        ).getId();
        // 2. DONATION_REQUEST_CANCELLED -> provider
        donationRequestService.cancelRequest(cancelledReqId);

        UUID rejectedReqId = donationRequestService.submitDonationRequest(
                donation.getId(), new CreateDonationRequest(new BigDecimal("3.00"), QuantityUnit.KG, "Req 2")
        ).getId();
        SecurityContextHolder.clearContext();

        // 3. DONATION_REQUEST_REJECTED -> NGO
        authenticateAs(provActive);
        donationRequestService.rejectRequest(rejectedReqId, new RejectDonationRequest("Out of stock for lot 2"));
        SecurityContextHolder.clearContext();

        // 4. DONATION_REQUEST_APPROVED -> NGO
        authenticateAs(ngoActive);
        UUID approvedReqId = donationRequestService.submitDonationRequest(
                donation.getId(), new CreateDonationRequest(new BigDecimal("5.00"), QuantityUnit.KG, "Req 3")
        ).getId();
        SecurityContextHolder.clearContext();
        authenticateAs(provActive);
        donationRequestService.approveRequest(approvedReqId);
        SecurityContextHolder.clearContext();

        // 5. PICKUP_SCHEDULED -> provider; 6. PICKUP_CANCELLED (NGO cancels) -> provider
        authenticateAs(ngoActive);
        UUID pCancelId = pickupService.schedulePickup(
                approvedReqId, new SchedulePickupRequest(now.plusHours(2), "100 Test Street", "Dock A")
        ).getId();
        pickupService.cancelPickup(pCancelId, new PickupStatusReasonRequest("Driver delayed"));

        // 7. Replacement PICKUP_SCHEDULED -> provider; 8. PICKUP_CONFIRMED -> NGO;
        // 9. PICKUP_RESCHEDULED -> provider; 10. PICKUP_STARTED -> provider; 11. PICKUP_FAILED (Prov fails) -> NGO
        UUID pFailId = pickupService.schedulePickup(
                approvedReqId, new SchedulePickupRequest(now.plusHours(3), "100 Test Street", "Dock B")
        ).getId();
        SecurityContextHolder.clearContext();
        authenticateAs(provActive);
        pickupService.confirmPickup(pFailId);
        SecurityContextHolder.clearContext();
        authenticateAs(ngoActive);
        pickupService.reschedulePickup(pFailId, new ReschedulePickupRequest(now.plusHours(4), "Traffic"));
        SecurityContextHolder.clearContext();
        authenticateAs(provActive);
        pickupService.confirmPickup(pFailId);
        SecurityContextHolder.clearContext();
        authenticateAs(ngoActive);
        pickupService.startPickup(pFailId);
        SecurityContextHolder.clearContext();
        authenticateAs(provActive);
        pickupService.failPickup(pFailId, new PickupStatusReasonRequest("Missed slot"));
        SecurityContextHolder.clearContext();

        // Final replacement completed via QR verification -> PICKUP_COMPLETED (both orgs)
        authenticateAs(ngoActive);
        UUID pDoneId = pickupService.schedulePickup(
                approvedReqId, new SchedulePickupRequest(now.plusHours(5), "100 Test Street", "Dock C")
        ).getId();
        SecurityContextHolder.clearContext();
        authenticateAs(provActive);
        pickupService.confirmPickup(pDoneId);
        SecurityContextHolder.clearContext();
        authenticateAs(ngoActive);
        pickupService.startPickup(pDoneId);
        SecurityContextHolder.clearContext();
        authenticateAs(provActive);
        String rawQrToken = collectionVerificationService.generateVerificationToken(pDoneId).getVerificationToken();
        SecurityContextHolder.clearContext();
        authenticateAs(ngoActive);
        collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawQrToken));
        SecurityContextHolder.clearContext();

        List<Notification> allNotifications = notificationRepository.findAll();
        Set<NotificationType> provTypes = allNotifications.stream()
                .filter(n -> n.getRecipient().getId().equals(provActive.getId()))
                .map(Notification::getType)
                .collect(Collectors.toSet());
        Set<NotificationType> ngoTypes = allNotifications.stream()
                .filter(n -> n.getRecipient().getId().equals(ngoActive.getId()))
                .map(Notification::getType)
                .collect(Collectors.toSet());

        assertTrue(provTypes.containsAll(Set.of(
                NotificationType.DONATION_REQUEST_CREATED,
                NotificationType.DONATION_REQUEST_CANCELLED,
                NotificationType.PICKUP_SCHEDULED,
                NotificationType.PICKUP_RESCHEDULED,
                NotificationType.PICKUP_STARTED,
                NotificationType.PICKUP_CANCELLED,
                NotificationType.PICKUP_COMPLETED
        )));
        assertTrue(ngoTypes.containsAll(Set.of(
                NotificationType.DONATION_REQUEST_APPROVED,
                NotificationType.DONATION_REQUEST_REJECTED,
                NotificationType.PICKUP_CONFIRMED,
                NotificationType.PICKUP_FAILED,
                NotificationType.PICKUP_COMPLETED
        )));

        // Inactive, locked, platform admin, and unrelated org users received zero notifications
        assertEquals(0, notificationRepository.countByRecipientIdAndReadAtIsNull(provLocked.getId()));
        assertEquals(0, notificationRepository.countByRecipientIdAndReadAtIsNull(ngoInactive.getId()));
        assertEquals(0, notificationRepository.countByRecipientIdAndReadAtIsNull(admin.getId()));
        assertEquals(0, notificationRepository.countByRecipientIdAndReadAtIsNull(unrelatedUser.getId()));

        // Raw QR token never leaks in notifications
        assertTrue(allNotifications.stream().noneMatch(n -> n.getMessage().contains(rawQrToken)));

        // Verify REST inbox APIs
        String provJwt = jwtService.generateToken(CustomUserDetails.fromUser(provActive));
        String ngoJwt = jwtService.generateToken(CustomUserDetails.fromUser(ngoActive));
        long initialProvUnread = notificationRepository.countByRecipientIdAndReadAtIsNull(provActive.getId());

        mockMvc.perform(get("/api/notifications/my/unread-count")
                        .header("Authorization", "Bearer " + provJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(initialProvUnread));

        Notification oneProvNotif = allNotifications.stream()
                .filter(n -> n.getRecipient().getId().equals(provActive.getId()))
                .findFirst().orElseThrow();

        // Cross-user mark-as-read -> 404
        mockMvc.perform(patch("/api/notifications/{id}/read", oneProvNotif.getId())
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isNotFound());

        // Mark one read twice -> idempotent readAt preserved
        mockMvc.perform(patch("/api/notifications/{id}/read", oneProvNotif.getId())
                        .header("Authorization", "Bearer " + provJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));
        LocalDateTime firstReadAt = notificationRepository.findById(oneProvNotif.getId()).orElseThrow().getReadAt();
        mockMvc.perform(patch("/api/notifications/{id}/read", oneProvNotif.getId())
                        .header("Authorization", "Bearer " + provJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));
        assertEquals(firstReadAt, notificationRepository.findById(oneProvNotif.getId()).orElseThrow().getReadAt());

        // Filtered unread list & read-all
        mockMvc.perform(get("/api/notifications/my")
                        .param("read", "false")
                        .header("Authorization", "Bearer " + provJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(initialProvUnread - 1));

        mockMvc.perform(patch("/api/notifications/my/read-all")
                        .header("Authorization", "Bearer " + provJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value((int) (initialProvUnread - 1)));

        assertEquals(0L, notificationRepository.countByRecipientIdAndReadAtIsNull(provActive.getId()));
        assertTrue(notificationRepository.countByRecipientIdAndReadAtIsNull(ngoActive.getId()) > 0);
    }

    @Test
    @DisplayName("Notification persistence failure rolls back business operations atomically in PostgreSQL")
    void notificationPersistenceFailureRollsBackBusinessOperationInPostgres() {
        LocalDateTime now = LocalDateTime.now();
        User provUser = saveUser(verifiedProvider, "prov-rb7@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser = saveUser(verifiedNgo, "ngo-rb7@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 10);
        DonationRequest pendingReq = donationRequestRepository.saveAndFlush(new DonationRequest(
                donation, verifiedNgo, new BigDecimal("5.00"), QuantityUnit.KG,
                DonationRequestStatus.PENDING, "Approve rollback check", null
        ));

        // 1. Fail notification insert during approveRequest -> request & donation must roll back
        inspector.reset();
        inspector.armFailureOnInsertInto(
                Thread.currentThread(), "notifications", new DataIntegrityViolationException("Simulated notif failure")
        );
        authenticateAs(provUser);
        assertThrows(DataIntegrityViolationException.class, () -> donationRequestService.approveRequest(pendingReq.getId()));
        inspector.reset();
        SecurityContextHolder.clearContext();

        assertEquals(DonationRequestStatus.PENDING, donationRequestRepository.findById(pendingReq.getId()).orElseThrow().getStatus());
        assertEquals(0L, notificationRepository.count());

        // 2. Fail notification insert during verifyCollection -> token, pickup, and verification must all roll back
        DonationRequest approvedReq = saveApprovedRequest(donation, verifiedNgo, "5.00");
        Pickup pickup = savePickup(approvedReq, PickupStatus.IN_PROGRESS, now.plusHours(2));
        authenticateAs(provUser);
        String rawToken = collectionVerificationService.generateVerificationToken(pickup.getId()).getVerificationToken();
        SecurityContextHolder.clearContext();

        inspector.reset();
        inspector.armFailureOnInsertInto(
                Thread.currentThread(), "notifications", new DataIntegrityViolationException("Simulated notif failure")
        );
        authenticateAs(ngoUser);
        assertThrows(DataIntegrityViolationException.class,
                () -> collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        inspector.reset();
        SecurityContextHolder.clearContext();

        Pickup rolledBackPickup = pickupRepository.findById(pickup.getId()).orElseThrow();
        assertEquals(PickupStatus.IN_PROGRESS, rolledBackPickup.getStatus());
        assertNull(rolledBackPickup.getActualCollectedAt());
        assertEquals(PickupVerificationTokenStatus.ACTIVE,
                pickupVerificationTokenRepository.findByPickupId(pickup.getId()).get(0).getStatus());
        assertEquals(0L, collectionVerificationRepository.countByPickupId(pickup.getId()));
        assertEquals(0L, notificationRepository.count());
    }

    @Test
    @DisplayName("Analytics endpoints aggregate only QR-verified COMPLETED collections, separate incompatible units, and isolate organisations")
    void analyticsAggregatesVerifiedCollectionsSeparatelyByUnitAndIsolatesOrgs() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        User prov1User = saveUser(verifiedProvider, "prov-an1@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngo1User = saveUser(verifiedNgo, "ngo-an1@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        Organisation otherProv = saveOrganisation(
                "Other Prov M7", OrganisationType.PROVIDER, "other-prov7@foodloop.local",
                "PROV-M7-2", OrganisationVerificationStatus.VERIFIED
        );
        Organisation otherNgo = saveOrganisation(
                "Other NGO M7", OrganisationType.NGO, "other-ngo7@foodloop.local",
                "NGO-M7-2", OrganisationVerificationStatus.VERIFIED
        );
        Organisation emptyNgo = saveOrganisation(
                "Empty NGO M7", OrganisationType.NGO, "empty-ngo7@foodloop.local",
                "NGO-M7-EMPTY", OrganisationVerificationStatus.VERIFIED
        );
        User otherProvUser = saveUser(otherProv, "other-prov-u@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User otherNgoUser = saveUser(otherNgo, "other-ngo-u@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User emptyNgoUser = saveUser(emptyNgo, "empty-ngo-u@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        // Verified Collection #1: BAKERY, 10.00 KG (today)
        FoodDonation d1 = foodDonationRepository.saveAndFlush(new FoodDonation(
                "Bread Lot", "Desc", FoodCategory.BAKERY, new BigDecimal("20.00"), QuantityUnit.KG,
                now.minusHours(2), now.plusHours(10), "Dry", "None", true, "100 St",
                DonationStatus.AVAILABLE, verifiedProvider
        ));
        DonationRequest r1 = saveApprovedRequest(d1, verifiedNgo, "10.00");
        Pickup p1 = savePickup(r1, PickupStatus.IN_PROGRESS, now.plusHours(2));
        completeViaQr(prov1User, ngo1User, p1);

        // Verified Collection #2: VEGETABLES, 4.00 BOX (yesterday)
        FoodDonation d2 = foodDonationRepository.saveAndFlush(new FoodDonation(
                "Veg Boxes", "Desc", FoodCategory.VEGETABLES, new BigDecimal("10.00"), QuantityUnit.BOX,
                now.minusDays(1).minusHours(2), now.plusHours(10), "Cool", "None", true, "100 St",
                DonationStatus.AVAILABLE, verifiedProvider
        ));
        DonationRequest r2 = donationRequestRepository.saveAndFlush(new DonationRequest(
                d2, verifiedNgo, new BigDecimal("4.00"), QuantityUnit.BOX,
                DonationRequestStatus.APPROVED, "Box req", null
        ));
        Pickup p2 = savePickup(r2, PickupStatus.IN_PROGRESS, now.plusHours(3));
        completeViaQr(prov1User, ngo1User, p2);
        LocalDateTime yesterday = now.minusDays(1);
        CollectionVerification cv2 = collectionVerificationRepository.findByPickupId(p2.getId()).orElseThrow();
        jdbcTemplate.update("UPDATE collection_verifications SET verified_at = ? WHERE id = ?",
                Timestamp.valueOf(yesterday), cv2.getId());

        // Non-counted #3: IN_PROGRESS pickup (no verification)
        Pickup pInProgress = savePickup(saveApprovedRequest(d1, verifiedNgo, "3.00"), PickupStatus.IN_PROGRESS, now.plusHours(4));
        assertEquals(PickupStatus.IN_PROGRESS, pInProgress.getStatus());

        // Non-counted #4: Pickup forced to COMPLETED directly via SQL WITHOUT CollectionVerification -> MUST BE EXCLUDED!
        Pickup pUnverifiedCompleted = savePickup(saveApprovedRequest(d1, verifiedNgo, "7.00"), PickupStatus.IN_PROGRESS, now.plusHours(4));
        jdbcTemplate.update("UPDATE pickups SET status = 'COMPLETED', actual_collected_at = ? WHERE id = ?",
                Timestamp.valueOf(now), pUnverifiedCompleted.getId());

        // Non-counted #5: Future-dated verifiedAt inserted via SQL -> MUST BE EXCLUDED from trends!
        FoodDonation dFuture = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 10);
        Pickup pFuture = savePickup(saveApprovedRequest(dFuture, verifiedNgo, "6.00"), PickupStatus.IN_PROGRESS, now.plusHours(5));
        completeViaQr(prov1User, ngo1User, pFuture);
        CollectionVerification cvFuture = collectionVerificationRepository.findByPickupId(pFuture.getId()).orElseThrow();
        jdbcTemplate.update("UPDATE collection_verifications SET verified_at = ? WHERE id = ?",
                Timestamp.valueOf(now.plusDays(3)), cvFuture.getId());

        // Other org's verified collection -> MUST BE ISOLATED
        FoodDonation dOther = saveDonation(otherProv, DonationStatus.AVAILABLE, now, 10);
        Pickup pOther = savePickup(saveApprovedRequest(dOther, otherNgo, "9.00"), PickupStatus.IN_PROGRESS, now.plusHours(2));
        completeViaQr(otherProvUser, otherNgoUser, pOther);

        String prov1Jwt = jwtService.generateToken(CustomUserDetails.fromUser(prov1User));
        String ngo1Jwt = jwtService.generateToken(CustomUserDetails.fromUser(ngo1User));
        String emptyNgoJwt = jwtService.generateToken(CustomUserDetails.fromUser(emptyNgoUser));

        // Overview counts all 3 verified pickups (p1, p2, pFuture) -> 2 units (BOX, KG) NOT combined
        // Note: trends query for [yesterday .. today] MUST return ONLY p2 (4 BOX yesterday) and p1 (10 KG today), excluding pFuture!
        mockMvc.perform(get("/api/analytics/my/overview")
                        .header("Authorization", "Bearer " + prov1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organisationType").value("PROVIDER"))
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(3))
                .andExpect(jsonPath("$.data.distinctPartnerOrganisations").value(1))
                .andExpect(jsonPath("$.data.distinctDonationsContributed").value(3))
                .andExpect(jsonPath("$.data.recordedCollectedQuantity").doesNotExist())
                .andExpect(jsonPath("$.data.totalsByUnit[0].quantityUnit").value("BOX"))
                .andExpect(jsonPath("$.data.totalsByUnit[0].recordedCollectedQuantity").value(4.00))
                .andExpect(jsonPath("$.data.totalsByUnit[1].quantityUnit").value("KG"))
                .andExpect(jsonPath("$.data.totalsByUnit[1].recordedCollectedQuantity").value(16.00));

        // NGO view matches same verified collections from NGO perspective
        mockMvc.perform(get("/api/analytics/my/overview")
                        .header("Authorization", "Bearer " + ngo1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organisationType").value("NGO"))
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(3))
                .andExpect(jsonPath("$.data.distinctPartnerOrganisations").value(1));

        // Category breakdown groups cleanly by (FoodCategory, QuantityUnit)
        mockMvc.perform(get("/api/analytics/my/category-breakdown")
                        .header("Authorization", "Bearer " + prov1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(3))
                .andExpect(jsonPath("$.data.categories[0].foodCategory").value("BAKERY"))
                .andExpect(jsonPath("$.data.categories[0].quantityUnit").value("KG"))
                .andExpect(jsonPath("$.data.categories[0].recordedCollectedQuantity").value(10.00));

        // Trends exclude future-dated record even when `to` extends into the future
        LocalDate fromDate = yesterday.toLocalDate();
        LocalDate futureTo = now.toLocalDate().plusDays(5);
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", fromDate.toString())
                        .param("to", futureTo.toString())
                        .header("Authorization", "Bearer " + prov1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.to").value(now.toLocalDate().toString()))
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(2))
                .andExpect(jsonPath("$.data.trends.length()").value(2));

        // Empty NGO receives zero counts and empty breakdowns
        mockMvc.perform(get("/api/analytics/my/overview")
                        .header("Authorization", "Bearer " + emptyNgoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(0))
                .andExpect(jsonPath("$.data.recordedCollectedQuantity").value(0))
                .andExpect(jsonPath("$.data.totalsByUnit.length()").value(0));

        // Invalid ranges -> 400
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", now.toLocalDate().toString())
                        .param("to", yesterday.toLocalDate().toString())
                        .header("Authorization", "Bearer " + prov1Jwt))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PostgreSQL trends enforce exclusive next-day midnight bounds (< to+1 00:00), clamp future ranges, and handle empty ranges")
    void exactMidnightAndEndOfDayTrendsBoundariesInPostgres() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        LocalDate day1 = today.minusDays(2);
        LocalDate day2 = today.minusDays(1);

        User provUser = saveUser(verifiedProvider, "prov-bound@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser = saveUser(verifiedNgo, "ngo-bound@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        Organisation isolatedNgo = saveOrganisation(
                "Other Bound NGO", OrganisationType.NGO, "obngo@foodloop.local",
                "NGO-BOUND-OTHER", OrganisationVerificationStatus.VERIFIED
        );
        User isolatedNgoUser = saveUser(isolatedNgo, "obngo-u@foodloop.local", UserRole.ORGANIZATION_ADMIN);

        FoodDonation d = foodDonationRepository.saveAndFlush(new FoodDonation(
                "Boundary Meals", "Meals", FoodCategory.COOKED_MEALS, new BigDecimal("50.00"), QuantityUnit.KG,
                now.minusHours(1), now.plusHours(10), "Hot", "None", true, "100 St",
                DonationStatus.AVAILABLE, verifiedProvider
        ));

        // 1. Exact start midnight of day1: 00:00:00.000000 -> INCLUDED in [day1 .. day1]
        Pickup pMidnightStart = savePickup(saveApprovedRequest(d, verifiedNgo, "3.00"), PickupStatus.IN_PROGRESS, now.plusHours(2));
        completeViaQr(provUser, ngoUser, pMidnightStart);
        CollectionVerification cvStart = collectionVerificationRepository.findByPickupId(pMidnightStart.getId()).orElseThrow();
        jdbcTemplate.update("UPDATE collection_verifications SET verified_at = ? WHERE id = ?",
                Timestamp.valueOf(day1.atStartOfDay()), cvStart.getId());

        // 2. Microsecond end-of-day on day1: 23:59:59.999999 -> MUST remain in day1, NOT round up to day2
        Pickup pEndOfDay = savePickup(saveApprovedRequest(d, verifiedNgo, "7.00"), PickupStatus.IN_PROGRESS, now.plusHours(3));
        completeViaQr(provUser, ngoUser, pEndOfDay);
        CollectionVerification cvEndOfDay = collectionVerificationRepository.findByPickupId(pEndOfDay.getId()).orElseThrow();
        jdbcTemplate.update("UPDATE collection_verifications SET verified_at = ? WHERE id = ?",
                Timestamp.valueOf(day1.atTime(23, 59, 59, 999_999_000)), cvEndOfDay.getId());

        // 3. Exact midnight of day2 (day1 + 1): 00:00:00.000000 -> EXCLUDED from to=day1, INCLUDED in to=day2
        Pickup pNextMidnight = savePickup(saveApprovedRequest(d, verifiedNgo, "11.00"), PickupStatus.IN_PROGRESS, now.plusHours(4));
        completeViaQr(provUser, ngoUser, pNextMidnight);
        CollectionVerification cvNextMidnight = collectionVerificationRepository.findByPickupId(pNextMidnight.getId()).orElseThrow();
        jdbcTemplate.update("UPDATE collection_verifications SET verified_at = ? WHERE id = ?",
                Timestamp.valueOf(day2.atStartOfDay()), cvNextMidnight.getId());

        String provJwt = jwtService.generateToken(CustomUserDetails.fromUser(provUser));
        String ngoJwt = jwtService.generateToken(CustomUserDetails.fromUser(ngoUser));
        String isolatedNgoJwt = jwtService.generateToken(CustomUserDetails.fromUser(isolatedNgoUser));

        // Window [day1 .. day1]: includes 00:00:00 and 23:59:59.999999 (total 10.00 KG), EXCLUDES day2 00:00:00!
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", day1.toString())
                        .param("to", day1.toString())
                        .header("Authorization", "Bearer " + provJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.from").value(day1.toString()))
                .andExpect(jsonPath("$.data.to").value(day1.toString()))
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(2))
                .andExpect(jsonPath("$.data.trends.length()").value(1))
                .andExpect(jsonPath("$.data.trends[0].date").value(day1.toString()))
                .andExpect(jsonPath("$.data.trends[0].recordedCollectedQuantity").value(10.00));

        // Window [day1 .. day2]: includes day1 (10.00) and day2 (11.00) -> 21.00 total across 2 days
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", day1.toString())
                        .param("to", day2.toString())
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(3))
                .andExpect(jsonPath("$.data.trends.length()").value(2))
                .andExpect(jsonPath("$.data.trends[1].date").value(day2.toString()))
                .andExpect(jsonPath("$.data.trends[1].recordedCollectedQuantity").value(11.00));

        // Pure future range clamps `to` to today and returns empty
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", today.plusDays(1).toString())
                        .param("to", today.plusDays(4).toString())
                        .header("Authorization", "Bearer " + provJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.to").value(today.toString()))
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(0))
                .andExpect(jsonPath("$.data.trends.length()").value(0));

        // Unrelated NGO remains completely isolated on the same date window
        mockMvc.perform(get("/api/analytics/my/trends")
                        .param("from", day1.toString())
                        .param("to", day2.toString())
                        .header("Authorization", "Bearer " + isolatedNgoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVerifiedCollections").value(0))
                .andExpect(jsonPath("$.data.trends.length()").value(0));
    }

    private void completeViaQr(User providerUser, User ngoUser, Pickup pickup) {
        authenticateAs(providerUser);
        String rawToken = collectionVerificationService.generateVerificationToken(pickup.getId()).getVerificationToken();
        SecurityContextHolder.clearContext();
        authenticateAs(ngoUser);
        collectionVerificationService.verifyCollection(new VerifyCollectionRequest(rawToken));
        SecurityContextHolder.clearContext();
    }
}
