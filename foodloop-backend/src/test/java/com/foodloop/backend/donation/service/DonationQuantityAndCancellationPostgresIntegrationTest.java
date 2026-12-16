package com.foodloop.backend.donation.service;

import com.foodloop.backend.common.exception.DuplicateResourceException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.notification.entity.Notification;
import com.foodloop.backend.notification.entity.NotificationRelatedEntityType;
import com.foodloop.backend.notification.entity.NotificationType;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.pickup.service.PickupPostgresTestSupport;
import com.foodloop.backend.request.dto.CreateDonationRequest;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.InsufficientDonationQuantityException;
import com.foodloop.backend.request.exception.InvalidDonationRequestException;
import com.foodloop.backend.request.service.DonationRequestService;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.verification.entity.CollectionVerification;
import com.foodloop.backend.verification.entity.PickupVerificationToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Opt-in PostgreSQL integration tests for Module 8.7.5A verifying remaining-quantity
 * calculations, NGO discovery filtering/sorting, request submission validation, and
 * transactional donation cancellation against {@code foodloop_test_db}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class DonationQuantityAndCancellationPostgresIntegrationTest extends PickupPostgresTestSupport {

    @Autowired
    private NgoDonationDiscoveryService ngoDonationDiscoveryService;

    @Autowired
    private DonationRequestService donationRequestService;

    private FoodDonation saveCustomDonation(
            Organisation provider,
            String title,
            String description,
            FoodCategory category,
            String quantity,
            DonationStatus status,
            LocalDateTime now,
            int hoursUntilDeadline
    ) {
        LocalDateTime availableUntil = now.plusHours(hoursUntilDeadline);
        LocalDateTime preparedAt = hoursUntilDeadline > 0 ? now.minusHours(1) : availableUntil.minusHours(2);
        return foodDonationRepository.saveAndFlush(new FoodDonation(
                title,
                description,
                category,
                new BigDecimal(quantity),
                QuantityUnit.KG,
                preparedAt,
                availableUntil,
                "Keep refrigerated",
                "None",
                true,
                "100 Test Street",
                status,
                provider
        ));
    }

    private DonationRequest saveRequest(
            FoodDonation donation,
            Organisation ngo,
            String quantity,
            DonationRequestStatus status
    ) {
        return donationRequestRepository.saveAndFlush(new DonationRequest(
                donation,
                ngo,
                new BigDecimal(quantity),
                QuantityUnit.KG,
                status,
                "Request " + status,
                null
        ));
    }

    @Test
    @DisplayName("Remaining quantity accurately reflects APPROVED requests across request/pickup lifecycle and batch provider listing")
    void remainingQuantityCalculationAndBatchProviderView() {
        LocalDateTime now = LocalDateTime.now();
        Organisation ngo2 = saveOrganisation("NGO Two", OrganisationType.NGO, "ngo2@foodloop.local", "NGO-PG-002", OrganisationVerificationStatus.VERIFIED);
        Organisation ngo3 = saveOrganisation("NGO Three", OrganisationType.NGO, "ngo3@foodloop.local", "NGO-PG-003", OrganisationVerificationStatus.VERIFIED);
        Organisation ngo4 = saveOrganisation("NGO Four", OrganisationType.NGO, "ngo4@foodloop.local", "NGO-PG-004", OrganisationVerificationStatus.VERIFIED);
        Organisation ngo5 = saveOrganisation("NGO Five", OrganisationType.NGO, "ngo5@foodloop.local", "NGO-PG-005", OrganisationVerificationStatus.VERIFIED);

        // Donation 1: 20.00 total -> PENDING(5), REJECTED(4), CANCELLED(3) do not reduce capacity
        FoodDonation donation1 = saveCustomDonation(
                verifiedProvider, "Donation One", "100%_Fresh Batch", FoodCategory.BAKERY, "20.00", DonationStatus.AVAILABLE, now, 8
        );
        saveRequest(donation1, verifiedNgo, "5.00", DonationRequestStatus.PENDING);
        saveRequest(donation1, ngo2, "4.00", DonationRequestStatus.REJECTED);
        saveRequest(donation1, ngo3, "3.00", DonationRequestStatus.CANCELLED);

        authenticateAs(verifiedProvider);
        FoodDonationResponse initial = foodDonationService.getDonationById(donation1.getId());
        assertEquals(0, new BigDecimal("20.00").compareTo(initial.getQuantity()));
        assertEquals(0, new BigDecimal("20.00").compareTo(initial.getRemainingQuantity()));

        // Approve 6.50 (with CANCELLED pickup) and 3.50 (with COMPLETED pickup + verification) -> 10.00 remaining
        DonationRequest approvedCancelledPickup = saveApprovedRequest(donation1, ngo4, "6.50");
        savePickup(approvedCancelledPickup, PickupStatus.CANCELLED, now.plusHours(2));

        DonationRequest approvedCompletedPickup = saveApprovedRequest(donation1, ngo5, "3.50");
        User provUser = saveUser(verifiedProvider, "prov-user@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        User ngoUser = saveUser(ngo5, "ngo5-user@foodloop.local", UserRole.ORGANIZATION_ADMIN);
        Pickup completedPickup = savePickup(approvedCompletedPickup, PickupStatus.IN_PROGRESS, now.plusHours(3));
        PickupVerificationToken token = pickupVerificationTokenRepository.saveAndFlush(
                new PickupVerificationToken(completedPickup, provUser, "b".repeat(64), now.plusMinutes(30))
        );
        completedPickup.markCompleted(now);
        pickupRepository.saveAndFlush(completedPickup);
        collectionVerificationRepository.saveAndFlush(
                new CollectionVerification(completedPickup, token, ngoUser, ngo5, verifiedProvider, now)
        );

        FoodDonationResponse afterApprovals = foodDonationService.getDonationById(donation1.getId());
        assertEquals(0, new BigDecimal("20.00").compareTo(afterApprovals.getQuantity()));
        assertEquals(0, new BigDecimal("10.00").compareTo(afterApprovals.getRemainingQuantity()));

        // Donation 2: forced over-approved sum (10 total, 12 approved) clamps remainingQuantity safely to 0
        FoodDonation donation2 = saveCustomDonation(
                verifiedProvider, "Donation Two", "Batch", FoodCategory.VEGETABLES, "10.00", DonationStatus.AVAILABLE, now, 8
        );
        saveApprovedRequest(donation2, verifiedNgo, "12.00");

        inspector.reset();
        List<FoodDonationResponse> providerList = foodDonationService.getMyDonations();
        assertEquals(2, providerList.size());
        FoodDonationResponse resp1 = providerList.stream().filter(d -> d.getId().equals(donation1.getId())).findFirst().orElseThrow();
        FoodDonationResponse resp2 = providerList.stream().filter(d -> d.getId().equals(donation2.getId())).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("10.00").compareTo(resp1.getRemainingQuantity()));
        assertEquals(0, BigDecimal.ZERO.compareTo(resp2.getRemainingQuantity()));

        long sumQueries = inspector.getStatements().stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> s.contains("sum(") && s.contains("donation_requests"))
                .count();
        assertEquals(1L, sumQueries, "getMyDonations must compute approved sums in a single batch query");
    }

    @Test
    @DisplayName("NGO discovery filters by remainingQuantity, sorts by remainingQuantity, excludes exhausted donations, and keeps pagination accurate")
    void ngoDiscoveryUsesRemainingQuantityForFilterSortExclusionAndPagination() {
        LocalDateTime now = LocalDateTime.now();
        Organisation pendingProvider = saveOrganisation("Pending Prov", OrganisationType.PROVIDER, "pend@foodloop.local", "PROV-PEND-1", OrganisationVerificationStatus.PENDING);
        Organisation ngo2 = saveOrganisation("NGO Disc 2", OrganisationType.NGO, "ngod2@foodloop.local", "NGO-D2", OrganisationVerificationStatus.VERIFIED);

        // Large total (30) with 25 approved -> remaining = 5.00
        FoodDonation rem5 = saveCustomDonation(verifiedProvider, "Soup A", "Warm batch 100%", FoodCategory.COOKED_MEALS, "30.00", DonationStatus.AVAILABLE, now, 6);
        saveApprovedRequest(rem5, ngo2, "25.00");

        // Medium total (12) with 2 approved -> remaining = 10.00
        FoodDonation rem10 = saveCustomDonation(verifiedProvider, "Soup B", "Fresh 100% batch", FoodCategory.COOKED_MEALS, "12.00", DonationStatus.AVAILABLE, now, 5);
        saveApprovedRequest(rem10, ngo2, "2.00");

        // Smallest total (15) with 0 approved (only PENDING 10) -> remaining = 15.00
        FoodDonation rem15 = saveCustomDonation(verifiedProvider, "Soup C", "Healthy 100%", FoodCategory.COOKED_MEALS, "15.00", DonationStatus.AVAILABLE, now, 4);
        saveRequest(rem15, ngo2, "10.00", DonationRequestStatus.PENDING);

        // Fully reserved (remaining = 0) still marked AVAILABLE -> must NOT be discoverable
        FoodDonation rem0Available = saveCustomDonation(verifiedProvider, "Soup Exhausted", "Empty", FoodCategory.COOKED_MEALS, "10.00", DonationStatus.AVAILABLE, now, 5);
        saveApprovedRequest(rem0Available, ngo2, "10.00");

        // Unverified provider & expired donations -> must NOT be discoverable
        saveCustomDonation(pendingProvider, "Unverified Soup", "Hidden", FoodCategory.COOKED_MEALS, "50.00", DonationStatus.AVAILABLE, now, 5);
        saveCustomDonation(verifiedProvider, "Expired Soup", "Hidden", FoodCategory.COOKED_MEALS, "50.00", DonationStatus.AVAILABLE, now, -1);

        authenticateAs(verifiedNgo);

        // 1. minQuantity=6.00 excludes rem5 (5 remaining even though total is 30!) and rem0
        PagedResponse<FoodDonationResponse> min6Page = ngoDonationDiscoveryService.browseAvailableDonations(
                FoodCategory.COOKED_MEALS, "100%", new BigDecimal("6.00"), now.plusHours(10), 0, 10, "quantity", "ASC"
        );
        assertEquals(2L, min6Page.getTotalElements());
        assertEquals(List.of(rem10.getId(), rem15.getId()), min6Page.getContent().stream().map(FoodDonationResponse::getId).toList());
        assertEquals(0, new BigDecimal("10.00").compareTo(min6Page.getContent().get(0).getRemainingQuantity()));
        assertEquals(0, new BigDecimal("15.00").compareTo(min6Page.getContent().get(1).getRemainingQuantity()));

        // 2. Sort DESC by remaining quantity across all 3 active items with size=2 pagination
        inspector.reset();
        PagedResponse<FoodDonationResponse> descPage0 = ngoDonationDiscoveryService.browseAvailableDonations(
                FoodCategory.COOKED_MEALS, null, null, null, 0, 2, "quantity", "DESC"
        );
        assertEquals(3L, descPage0.getTotalElements());
        assertEquals(2, descPage0.getTotalPages());
        assertEquals(List.of(rem15.getId(), rem10.getId()), descPage0.getContent().stream().map(FoodDonationResponse::getId).toList());
        long page0SumQueries = inspector.getStatements().stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> s.contains("sum(") && s.contains("donation_requests"))
                .count();
        assertTrue(page0SumQueries <= 2L,
                "Discovery page 0 must execute at most 1 grouped query + 1 count query, executed: " + page0SumQueries);

        inspector.reset();
        PagedResponse<FoodDonationResponse> descPage1 = ngoDonationDiscoveryService.browseAvailableDonations(
                FoodCategory.COOKED_MEALS, null, null, null, 1, 2, "quantity", "DESC"
        );
        assertEquals(3L, descPage1.getTotalElements());
        assertEquals(List.of(rem5.getId()), descPage1.getContent().stream().map(FoodDonationResponse::getId).toList());
        assertEquals(0, new BigDecimal("5.00").compareTo(descPage1.getContent().get(0).getRemainingQuantity()));
        long page1SumQueries = inspector.getStatements().stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> s.contains("sum(") && s.contains("donation_requests"))
                .count();
        assertEquals(1L, page1SumQueries,
                "Discovery final partial page must execute only 1 grouped query without count or per-row queries");

        // 3. Detail endpoint rejects exhausted donation with 404 and returns accurate remaining for partial
        assertThrows(FoodDonationNotFoundException.class,
                () -> ngoDonationDiscoveryService.getDiscoverableDonationById(rem0Available.getId()));
        FoodDonationResponse detail = ngoDonationDiscoveryService.getDiscoverableDonationById(rem5.getId());
        assertEquals(0, new BigDecimal("30.00").compareTo(detail.getQuantity()));
        assertEquals(0, new BigDecimal("5.00").compareTo(detail.getRemainingQuantity()));
    }

    @Test
    @DisplayName("Request submission validates remaining quantity under lock and prevents stale over-reservation during concurrent approval")
    void requestSubmissionValidatesRemainingQuantityAndSerializesAgainstApproval() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        Organisation ngo2 = saveOrganisation("NGO Sub 2", OrganisationType.NGO, "ngos2@foodloop.local", "NGO-S2", OrganisationVerificationStatus.VERIFIED);
        Organisation ngo3 = saveOrganisation("NGO Sub 3", OrganisationType.NGO, "ngos3@foodloop.local", "NGO-S3", OrganisationVerificationStatus.VERIFIED);

        // 20 total, 12 already APPROVED -> 8 remaining
        FoodDonation donation = saveCustomDonation(verifiedProvider, "Rice Crates", "Basmati", FoodCategory.PACKAGED_FOOD, "20.00", DonationStatus.AVAILABLE, now, 6);
        DonationRequest pendingForNgo2 = saveRequest(donation, ngo2, "10.00", DonationRequestStatus.PENDING);

        // First approve 12 for ngo3 via a separate request
        DonationRequest approved12 = saveApprovedRequest(donation, ngo3, "12.00");
        assertNotNull(approved12.getId());

        // ngo1 attempts to request 10 (<= 20 total, > 8 remaining) -> 409 InsufficientDonationQuantityException
        authenticateAs(verifiedNgo);
        assertThrows(InsufficientDonationQuantityException.class, () -> donationRequestService.submitDonationRequest(
                donation.getId(), new CreateDonationRequest(new BigDecimal("10.00"), "Exceeds remaining")
        ));

        // Request of 5 (<= 8 remaining) succeeds
        DonationRequestResponse submitted5 = donationRequestService.submitDonationRequest(
                donation.getId(), new CreateDonationRequest(new BigDecimal("5.00"), "Within remaining")
        );
        assertEquals(DonationRequestStatus.PENDING, submitted5.getStatus());

        // Duplicate active request by same NGO still throws DuplicateResourceException
        assertThrows(DuplicateResourceException.class, () -> donationRequestService.submitDonationRequest(
                donation.getId(), new CreateDonationRequest(new BigDecimal("2.00"), "Duplicate")
        ));

        // Now test concurrent submit vs approve serialization on a fresh donation (20 total)
        FoodDonation raceDonation = saveCustomDonation(verifiedProvider, "Race Rice", "Bulk", FoodCategory.PACKAGED_FOOD, "20.00", DonationStatus.AVAILABLE, now, 6);
        DonationRequest prePending15 = saveRequest(raceDonation, ngo2, "15.00", DonationRequestStatus.PENDING);

        inspector.reset();
        CountDownLatch submitPausedBeforeLock = new CountDownLatch(1);
        CountDownLatch approveCommitted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> ngoSubmitFuture = executor.submit(() -> {
            inspector.armPauseBeforeLockOnTable(
                    Thread.currentThread(),
                    "food_donations",
                    submitPausedBeforeLock,
                    approveCommitted
            );
            authenticateAs(verifiedNgo);
            try {
                donationRequestService.submitDonationRequest(
                        raceDonation.getId(),
                        new CreateDonationRequest(new BigDecimal("10.00"), "Concurrent submit")
                );
                return "SUBMITTED";
            } catch (InsufficientDonationQuantityException | InvalidDonationRequestException ex) {
                return "REJECTED_CAPACITY";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        assertTrue(submitPausedBeforeLock.await(15, TimeUnit.SECONDS),
                "submitDonationRequest thread did not reach FoodDonation lock");

        Future<DonationRequestStatus> approveFuture = executor.submit(() -> {
            authenticateAs(verifiedProvider);
            try {
                return donationRequestService.approveRequest(prePending15.getId()).getStatus();
            } finally {
                approveCommitted.countDown();
                SecurityContextHolder.clearContext();
            }
        });

        assertEquals(DonationRequestStatus.APPROVED, approveFuture.get(15, TimeUnit.SECONDS));
        assertEquals("REJECTED_CAPACITY", ngoSubmitFuture.get(15, TimeUnit.SECONDS),
                "Concurrent submit must see newly approved 15.00 (5.00 remaining) and reject 10.00");
        executor.shutdownNow();

        // pendingForNgo2 unused suppression check
        assertNotNull(pendingForNgo2.getId());
    }

    @Test
    @DisplayName("Donation cancellation closes PENDING/APPROVED requests atomically, preserves REJECTED/CANCELLED, notifies NGOs, and rolls back on notification failure")
    void donationCancellationLifecycleAndNotificationRollback() {
        LocalDateTime now = LocalDateTime.now();
        Organisation ngoPending = saveOrganisation("NGO Pend", OrganisationType.NGO, "ngop@foodloop.local", "NGO-P1", OrganisationVerificationStatus.VERIFIED);
        Organisation ngoApproved = saveOrganisation("NGO Appr", OrganisationType.NGO, "ngoa@foodloop.local", "NGO-A1", OrganisationVerificationStatus.VERIFIED);
        Organisation ngoRejected = saveOrganisation("NGO Rej", OrganisationType.NGO, "ngor@foodloop.local", "NGO-R1", OrganisationVerificationStatus.VERIFIED);
        Organisation ngoCancelled = saveOrganisation("NGO Canc", OrganisationType.NGO, "ngoc@foodloop.local", "NGO-C1", OrganisationVerificationStatus.VERIFIED);

        User pendingUser1 = saveUser(ngoPending, "p1@ngo.local", UserRole.ORGANIZATION_ADMIN);
        User pendingUser2 = saveUser(ngoPending, "p2@ngo.local", UserRole.ORGANIZATION_MEMBER);
        User approvedUser = saveUser(ngoApproved, "a1@ngo.local", UserRole.ORGANIZATION_ADMIN);
        User rejectedUser = saveUser(ngoRejected, "r1@ngo.local", UserRole.ORGANIZATION_ADMIN);
        User cancelledUser = saveUser(ngoCancelled, "c1@ngo.local", UserRole.ORGANIZATION_ADMIN);

        FoodDonation donation = saveCustomDonation(verifiedProvider, "Cancellable Fruit", "Apples", FoodCategory.FRUITS, "20.00", DonationStatus.AVAILABLE, now, 6);
        DonationRequest reqPending = saveRequest(donation, ngoPending, "4.00", DonationRequestStatus.PENDING);
        DonationRequest reqApproved = saveApprovedRequest(donation, ngoApproved, "6.00");
        DonationRequest reqRejected = saveRequest(donation, ngoRejected, "5.00", DonationRequestStatus.REJECTED);
        DonationRequest reqCancelled = saveRequest(donation, ngoCancelled, "5.00", DonationRequestStatus.CANCELLED);

        // 1. Blocking pickup blocks cancellation and preserves everything
        Pickup activePickup = savePickup(reqApproved, PickupStatus.SCHEDULED, now.plusHours(2));
        authenticateAs(verifiedProvider);
        assertThrows(PickupConflictException.class, () -> foodDonationService.cancelDonation(donation.getId()));
        assertEquals(DonationStatus.AVAILABLE, foodDonationRepository.findById(donation.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.APPROVED, donationRequestRepository.findById(reqApproved.getId()).orElseThrow().getStatus());

        // Move pickup to non-blocking CANCELLED so donation cancellation becomes permitted
        activePickup.transitionStatus(PickupStatus.CANCELLED);
        activePickup.setStatusReason("Rescheduled off");
        pickupRepository.saveAndFlush(activePickup);

        // 2. Simulate notification DB failure -> must roll back BOTH donation & request status updates
        inspector.reset();
        inspector.armFailureOnInsertInto(Thread.currentThread(), "notifications", new RuntimeException("Simulated notification DB failure"));
        assertThrows(RuntimeException.class, () -> foodDonationService.cancelDonation(donation.getId()));

        assertEquals(DonationStatus.AVAILABLE, foodDonationRepository.findById(donation.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.PENDING, donationRequestRepository.findById(reqPending.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.APPROVED, donationRequestRepository.findById(reqApproved.getId()).orElseThrow().getStatus());
        assertEquals(0, notificationRepository.count());

        // 3. Normal cancellation succeeds atomically with canonical lock order and notifications
        inspector.reset();
        FoodDonationResponse cancelledResp = foodDonationService.cancelDonation(donation.getId());
        assertEquals(DonationStatus.CANCELLED, cancelledResp.getStatus());
        inspector.assertCanonicalLockOrder(false);

        assertEquals(DonationRequestStatus.CANCELLED, donationRequestRepository.findById(reqPending.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.CANCELLED, donationRequestRepository.findById(reqApproved.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.REJECTED, donationRequestRepository.findById(reqRejected.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.CANCELLED, donationRequestRepository.findById(reqCancelled.getId()).orElseThrow().getStatus());

        List<Notification> allNotifs = notificationRepository.findAll();
        assertEquals(3, allNotifs.size(), "Expected 2 users in ngoPending + 1 user in ngoApproved = 3 notifications");
        assertTrue(allNotifs.stream().allMatch(n ->
                n.getType() == NotificationType.DONATION_CANCELLED
                        && n.getRelatedEntityType() == NotificationRelatedEntityType.DONATION
                        && donation.getId().equals(n.getRelatedEntityId())));
        assertEquals(1L, allNotifs.stream().filter(n -> n.getRecipient().getId().equals(pendingUser1.getId())).count());
        assertEquals(1L, allNotifs.stream().filter(n -> n.getRecipient().getId().equals(pendingUser2.getId())).count());
        assertEquals(1L, allNotifs.stream().filter(n -> n.getRecipient().getId().equals(approvedUser.getId())).count());
        assertEquals(0L, allNotifs.stream().filter(n -> n.getRecipient().getId().equals(rejectedUser.getId())).count());
        assertEquals(0L, allNotifs.stream().filter(n -> n.getRecipient().getId().equals(cancelledUser.getId())).count());
    }

    @Test
    @DisplayName("Concurrent cancelDonation and approveRequest serialize under PostgreSQL locks and never leave an APPROVED request on a CANCELLED donation")
    void concurrentCancelDonationAndApproveRequestNeverLeaveApprovedRequestOnCancelledDonation() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveCustomDonation(verifiedProvider, "Concurrent Fruit", "Oranges", FoodCategory.FRUITS, "20.00", DonationStatus.AVAILABLE, now, 6);
        DonationRequest pendingReq = saveRequest(donation, verifiedNgo, "10.00", DonationRequestStatus.PENDING);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<String> cancelTask = () -> {
            authenticateAs(verifiedProvider);
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            try {
                foodDonationService.cancelDonation(donation.getId());
                return "CANCELLED";
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Callable<String> approveTask = () -> {
            authenticateAs(verifiedProvider);
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            try {
                donationRequestService.approveRequest(pendingReq.getId());
                return "APPROVED";
            } catch (InvalidDonationRequestException ex) {
                return "REJECTED_CANCELLED_STATE";
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<String> cancelFuture = executor.submit(cancelTask);
        Future<String> approveFuture = executor.submit(approveTask);
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();

        String cancelOutcome = cancelFuture.get(15, TimeUnit.SECONDS);
        String approveOutcome = approveFuture.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertEquals("CANCELLED", cancelOutcome);
        DonationStatus finalDonationStatus = foodDonationRepository.findById(donation.getId()).orElseThrow().getStatus();
        DonationRequestStatus finalRequestStatus = donationRequestRepository.findById(pendingReq.getId()).orElseThrow().getStatus();

        assertEquals(DonationStatus.CANCELLED, finalDonationStatus);
        assertEquals(DonationRequestStatus.CANCELLED, finalRequestStatus,
                "Regardless of lock winner (approveOutcome=" + approveOutcome
                        + "), final cancelled donation must never retain an APPROVED request");
    }
}
