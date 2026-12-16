package com.foodloop.backend.pickup.service;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.pickup.dto.PickupResponse;
import com.foodloop.backend.pickup.dto.PickupStatusReasonRequest;
import com.foodloop.backend.pickup.dto.ReschedulePickupRequest;
import com.foodloop.backend.pickup.dto.SchedulePickupRequest;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real PostgreSQL concurrency and locking integration tests for Module 5.3.
 * Executes against {@code foodloop_test_db} when {@code -Dfoodloop.postgres.integration=true}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class PickupConcurrencyPostgresIntegrationTest extends PickupPostgresTestSupport {

    @Test
    @DisplayName("Proof: Concurrent workers execute on distinct PostgreSQL transaction IDs")
    void concurrentThreadsExecuteInDistinctPostgresTransactions() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 6);

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<Long> txTask = () -> {
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            return requiresNewTx().execute(status -> {
                foodDonationRepository.findByIdForUpdate(donation.getId()).orElseThrow();
                return currentPostgresXactId();
            });
        };

        Future<Long> f1 = executor.submit(txTask);
        Future<Long> f2 = executor.submit(txTask);
        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        Set<Long> txIds = new HashSet<>(List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS)));
        executor.shutdownNow();

        assertEquals(2, txIds.size(), "Concurrent threads must execute in distinct PostgreSQL transactions");
    }

    @Test
    @DisplayName("Scenario A: Concurrent pickup scheduling allows exactly one blocking pickup and leaves approved quantity intact")
    void scenarioA_concurrentPickupSchedulingAllowsExactlyOne() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 6);
        DonationRequest approvedRequest = saveApprovedRequest(donation, verifiedNgo, "12.00");

        inspector.reset();

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<String> scheduleTask = () -> {
            authenticateAs(verifiedNgo);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                PickupResponse response = pickupService.schedulePickup(
                        approvedRequest.getId(),
                        new SchedulePickupRequest(now.plusHours(2), "100 Test Street", "Gate 1")
                );
                return "SCHEDULED:" + response.getId();
            } catch (PickupConflictException ex) {
                return "CONFLICT";
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<String> f1 = executor.submit(scheduleTask);
        Future<String> f2 = executor.submit(scheduleTask);
        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        List<String> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        executor.shutdownNow();

        assertEquals(1, outcomes.stream().filter(s -> s.startsWith("SCHEDULED:")).count(),
                "Expected exactly one scheduling success, got: " + outcomes);
        assertEquals(1, outcomes.stream().filter("CONFLICT"::equals).count(),
                "Expected exactly one scheduling conflict, got: " + outcomes);

        List<Pickup> pickups = pickupRepository.findAll();
        assertEquals(1, pickups.size());
        assertEquals(PickupStatus.SCHEDULED, pickups.get(0).getStatus());

        DonationRequest reloadedRequest = donationRequestRepository.findById(approvedRequest.getId()).orElseThrow();
        assertEquals(DonationRequestStatus.APPROVED, reloadedRequest.getStatus());
        assertEquals(0, new BigDecimal("12.00").compareTo(reloadedRequest.getRequestedQuantity()));
        assertEquals(0, new BigDecimal("12.00").compareTo(
                donationRequestRepository.sumApprovedQuantityByDonationId(donation.getId())
        ));
        inspector.assertCanonicalLockOrder(false);
    }

    @Test
    @DisplayName("Scenario B: Confirm vs Cancel serializes through parent FoodDonation lock with consistent single-record outcome")
    void scenarioB_confirmVersusCancelSerializesThroughParentLock() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 6);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");

        // 1. Concurrent barrier race
        Pickup pickup = savePickup(request, PickupStatus.SCHEDULED, now.plusHours(2));
        inspector.reset();

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> confirmFuture = executor.submit(() -> {
            authenticateAs(verifiedProvider);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                return "CONFIRMED:" + pickupService.confirmPickup(pickup.getId()).getStatus();
            } catch (InvalidPickupOperationException ex) {
                return "INVALID_OP";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        Future<String> cancelFuture = executor.submit(() -> {
            authenticateAs(verifiedNgo);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                return "CANCELLED:" + pickupService.cancelPickup(
                        pickup.getId(),
                        new PickupStatusReasonRequest("NGO vehicle unavailable")
                ).getStatus();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        String confirmOutcome = confirmFuture.get(15, TimeUnit.SECONDS);
        String cancelOutcome = cancelFuture.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();

        // Both CONFIRMED -> CANCELLED and CANCELLED -> InvalidOperation(confirm) are valid serial outcomes
        assertTrue("CONFIRMED:CONFIRMED".equals(confirmOutcome) || "INVALID_OP".equals(confirmOutcome),
                "Unexpected confirm outcome: " + confirmOutcome);
        assertEquals("CANCELLED:CANCELLED", cancelOutcome);

        List<Pickup> all = pickupRepository.findAll();
        assertEquals(1, all.size());
        assertEquals(PickupStatus.CANCELLED, all.get(0).getStatus());
        inspector.assertCanonicalLockOrder(true);

        // 2. Deterministic ordering: cancel commits BEFORE confirm acquires FoodDonation lock -> confirm rejects with 400
        Pickup pickup2 = savePickup(request, PickupStatus.SCHEDULED, now.plusHours(3));
        inspector.reset();

        CountDownLatch beforeConfirmDonationLock = new CountDownLatch(1);
        CountDownLatch cancelDoneLatch = new CountDownLatch(1);
        ExecutorService detExecutor = Executors.newFixedThreadPool(2);

        Future<String> pausedConfirm = detExecutor.submit(() -> {
            inspector.armPauseBeforeLockOnTable(
                    Thread.currentThread(), "food_donations", beforeConfirmDonationLock, cancelDoneLatch
            );
            authenticateAs(verifiedProvider);
            try {
                pickupService.confirmPickup(pickup2.getId());
                return "UNEXPECTED_SUCCESS";
            } catch (InvalidPickupOperationException ex) {
                return "REJECTED_CANCELLED";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        assertTrue(beforeConfirmDonationLock.await(15, TimeUnit.SECONDS));
        Future<PickupStatus> firstCancel = detExecutor.submit(() -> {
            authenticateAs(verifiedNgo);
            try {
                return pickupService.cancelPickup(
                        pickup2.getId(), new PickupStatusReasonRequest("Cancelled first")
                ).getStatus();
            } finally {
                cancelDoneLatch.countDown();
                SecurityContextHolder.clearContext();
            }
        });

        assertEquals(PickupStatus.CANCELLED, firstCancel.get(15, TimeUnit.SECONDS));
        assertEquals("REJECTED_CANCELLED", pausedConfirm.get(15, TimeUnit.SECONDS));
        detExecutor.shutdownNow();
        assertEquals(PickupStatus.CANCELLED, pickupRepository.findById(pickup2.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Scenario C: Reschedule vs Confirm preserves lock order, returns pickup to SCHEDULED, and enforces reconfirmation")
    void scenarioC_rescheduleVersusConfirmPreservesOrderAndReconfirmation() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 10);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");
        Pickup pickup = savePickup(request, PickupStatus.CONFIRMED, now.plusHours(2));
        LocalDateTime revisedTime = now.plusHours(5).withNano(0);

        inspector.reset();

        // Deterministic Ordering: Confirm attempts lock after preflight while NGO Reschedule commits first -> Confirm confirms revisedTime
        // Then test Confirm commits/rejects BEFORE Reschedule -> Pickup remains SCHEDULED and requires reconfirmation before start!
        CountDownLatch beforeRescheduleLock = new CountDownLatch(1);
        CountDownLatch confirmAttemptDone = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<PickupStatus> rescheduleFuture = executor.submit(() -> {
            inspector.armPauseBeforeLockOnTable(
                    Thread.currentThread(), "food_donations", beforeRescheduleLock, confirmAttemptDone
            );
            authenticateAs(verifiedNgo);
            try {
                return pickupService.reschedulePickup(
                        pickup.getId(),
                        new ReschedulePickupRequest(revisedTime, "Traffic delay")
                ).getStatus();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        assertTrue(beforeRescheduleLock.await(15, TimeUnit.SECONDS));

        Future<String> earlyConfirmFuture = executor.submit(() -> {
            authenticateAs(verifiedProvider);
            try {
                pickupService.confirmPickup(pickup.getId());
                return "UNEXPECTED_CONFIRM";
            } catch (InvalidPickupOperationException ex) {
                return "REJECTED_ALREADY_CONFIRMED";
            } finally {
                confirmAttemptDone.countDown();
                SecurityContextHolder.clearContext();
            }
        });

        assertEquals("REJECTED_ALREADY_CONFIRMED", earlyConfirmFuture.get(15, TimeUnit.SECONDS));
        assertEquals(PickupStatus.SCHEDULED, rescheduleFuture.get(15, TimeUnit.SECONDS));
        executor.shutdownNow();

        Pickup afterReschedule = pickupRepository.findById(pickup.getId()).orElseThrow();
        assertEquals(PickupStatus.SCHEDULED, afterReschedule.getStatus());
        assertEquals(revisedTime, afterReschedule.getScheduledPickupAt().withNano(0));
        inspector.assertCanonicalLockOrder(true);

        // Start must fail while pickup is back in SCHEDULED
        authenticateAs(verifiedNgo);
        assertThrows(InvalidPickupOperationException.class, () -> pickupService.startPickup(pickup.getId()));
        SecurityContextHolder.clearContext();

        // Provider reconfirmation allows NGO to start
        authenticateAs(verifiedProvider);
        assertEquals(PickupStatus.CONFIRMED, pickupService.confirmPickup(pickup.getId()).getStatus());
        SecurityContextHolder.clearContext();

        authenticateAs(verifiedNgo);
        assertEquals(PickupStatus.IN_PROGRESS, pickupService.startPickup(pickup.getId()).getStatus());
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Scenario D: Start vs Cancel is strictly mutually exclusive under parent lock and keeps approved quantity intact")
    void scenarioD_startVersusCancelIsMutuallyExclusive() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.FULLY_RESERVED, now, 8);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "20.00");
        Pickup pickup = savePickup(request, PickupStatus.CONFIRMED, now.plusHours(3));

        inspector.reset();

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> startFuture = executor.submit(() -> {
            authenticateAs(verifiedNgo);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                return "STARTED:" + pickupService.startPickup(pickup.getId()).getStatus();
            } catch (InvalidPickupOperationException ex) {
                return "REJECTED";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        Future<String> cancelFuture = executor.submit(() -> {
            authenticateAs(verifiedProvider);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                return "CANCELLED:" + pickupService.cancelPickup(
                        pickup.getId(),
                        new PickupStatusReasonRequest("Provider unable to hand over")
                ).getStatus();
            } catch (InvalidPickupOperationException ex) {
                return "REJECTED";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        String startOutcome = startFuture.get(15, TimeUnit.SECONDS);
        String cancelOutcome = cancelFuture.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();

        boolean startWon = "STARTED:IN_PROGRESS".equals(startOutcome) && "REJECTED".equals(cancelOutcome);
        boolean cancelWon = "REJECTED".equals(startOutcome) && "CANCELLED:CANCELLED".equals(cancelOutcome);
        assertTrue(startWon || cancelWon,
                "Expected mutually exclusive outcomes, got start=" + startOutcome + ", cancel=" + cancelOutcome);

        Pickup reloaded = pickupRepository.findById(pickup.getId()).orElseThrow();
        assertEquals(startWon ? PickupStatus.IN_PROGRESS : PickupStatus.CANCELLED, reloaded.getStatus());

        DonationRequest reloadedReq = donationRequestRepository.findById(request.getId()).orElseThrow();
        assertEquals(DonationRequestStatus.APPROVED, reloadedReq.getStatus());
        assertEquals(0, new BigDecimal("20.00").compareTo(reloadedReq.getRequestedQuantity()));
        inspector.assertCanonicalLockOrder(true);
    }

    @Test
    @DisplayName("Scenario E: Failing a pickup retains FAILED history and allows a single blocking replacement without releasing quantity")
    void scenarioE_failPermitsReplacementWhileKeepingFailedHistoryAndApprovedQuantity() {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.FULLY_RESERVED, now, 10);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "20.00");

        authenticateAs(verifiedNgo);
        PickupResponse initial = pickupService.schedulePickup(
                request.getId(), new SchedulePickupRequest(now.plusHours(2), "100 Test Street", "First trip")
        );
        SecurityContextHolder.clearContext();

        authenticateAs(verifiedProvider);
        pickupService.confirmPickup(initial.getId());
        SecurityContextHolder.clearContext();

        authenticateAs(verifiedNgo);
        pickupService.startPickup(initial.getId());
        PickupResponse failed = pickupService.failPickup(
                initial.getId(), new PickupStatusReasonRequest("Refrigerated van breakdown")
        );
        assertEquals(PickupStatus.FAILED, failed.getStatus());

        // Replacement pickup succeeds
        PickupResponse replacement = pickupService.schedulePickup(
                request.getId(), new SchedulePickupRequest(now.plusHours(4), "100 Test Street", "Second trip")
        );
        assertEquals(PickupStatus.SCHEDULED, replacement.getStatus());
        assertNotEquals(initial.getId(), replacement.getId());

        // Another scheduling attempt while replacement is blocking fails with 409
        assertThrows(PickupConflictException.class, () -> pickupService.schedulePickup(
                request.getId(), new SchedulePickupRequest(now.plusHours(5), "100 Test Street", "Third trip")
        ));
        SecurityContextHolder.clearContext();

        List<Pickup> all = pickupRepository.findAll();
        assertEquals(2, all.size());
        assertEquals(1, all.stream().filter(p -> p.getStatus() == PickupStatus.FAILED).count());
        assertEquals(1, all.stream().filter(p -> p.getStatus() == PickupStatus.SCHEDULED).count());

        DonationRequest reloadedReq = donationRequestRepository.findById(request.getId()).orElseThrow();
        assertEquals(DonationRequestStatus.APPROVED, reloadedReq.getStatus());
        assertEquals(0, new BigDecimal("20.00").compareTo(reloadedReq.getRequestedQuantity()));
    }

    @Test
    @DisplayName("Scenario F: Parent FoodDonation lock serializes donation cancellation against confirm, cancel, and fail pickup")
    void scenarioF_donationCancellationSerializesWithActivePickupTransitions() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        // 1. Confirm vs Cancel Donation (active pickup blocks donation cancellation)
        FoodDonation d1 = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 6);
        DonationRequest r1 = saveApprovedRequest(d1, verifiedNgo, "10.00");
        Pickup p1 = savePickup(r1, PickupStatus.SCHEDULED, now.plusHours(2));

        CountDownLatch ready1 = new CountDownLatch(2);
        CountDownLatch start1 = new CountDownLatch(1);
        ExecutorService exec1 = Executors.newFixedThreadPool(2);

        Future<PickupStatus> confirm1 = exec1.submit(() -> {
            authenticateAs(verifiedProvider);
            ready1.countDown();
            assertTrue(start1.await(10, TimeUnit.SECONDS));
            try {
                return pickupService.confirmPickup(p1.getId()).getStatus();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
        Future<String> cancelDonation1 = exec1.submit(() -> {
            authenticateAs(verifiedProvider);
            ready1.countDown();
            assertTrue(start1.await(10, TimeUnit.SECONDS));
            try {
                foodDonationService.cancelDonation(d1.getId());
                return "CANCELLED";
            } catch (PickupConflictException ex) {
                return "BLOCKED_BY_PICKUP";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
        assertTrue(ready1.await(10, TimeUnit.SECONDS));
        start1.countDown();

        assertEquals(PickupStatus.CONFIRMED, confirm1.get(15, TimeUnit.SECONDS));
        assertEquals("BLOCKED_BY_PICKUP", cancelDonation1.get(15, TimeUnit.SECONDS));
        exec1.shutdownNow();
        assertEquals(DonationStatus.AVAILABLE, foodDonationRepository.findById(d1.getId()).orElseThrow().getStatus());

        // 2. Cancel Pickup vs Cancel Donation (when cancelPickup releases blocking status first, cancelDonation succeeds; then replacement blocked)
        CountDownLatch beforeDonationCancelLock2 = new CountDownLatch(1);
        CountDownLatch cancelPickupCommitted2 = new CountDownLatch(1);
        ExecutorService exec2 = Executors.newFixedThreadPool(2);

        Future<DonationStatus> donationCancelAfterPickupCancel = exec2.submit(() -> {
            inspector.armPauseBeforeLockOnTable(
                    Thread.currentThread(), "food_donations", beforeDonationCancelLock2, cancelPickupCommitted2
            );
            authenticateAs(verifiedProvider);
            try {
                return foodDonationService.cancelDonation(d1.getId()).getStatus();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
        assertTrue(beforeDonationCancelLock2.await(15, TimeUnit.SECONDS));
        Future<PickupStatus> pickupCancelFirst = exec2.submit(() -> {
            authenticateAs(verifiedNgo);
            try {
                return pickupService.cancelPickup(p1.getId(), new PickupStatusReasonRequest("Cancel before donation"))
                        .getStatus();
            } finally {
                cancelPickupCommitted2.countDown();
                SecurityContextHolder.clearContext();
            }
        });

        assertEquals(PickupStatus.CANCELLED, pickupCancelFirst.get(15, TimeUnit.SECONDS));
        assertEquals(DonationStatus.CANCELLED, donationCancelAfterPickupCancel.get(15, TimeUnit.SECONDS));
        exec2.shutdownNow();

        authenticateAs(verifiedNgo);
        assertThrows(PickupConflictException.class, () -> pickupService.schedulePickup(
                r1.getId(), new SchedulePickupRequest(now.plusHours(3), "100 Test Street", null)
        ));
        SecurityContextHolder.clearContext();

        // 3. Fail Pickup vs Cancel Donation
        FoodDonation d2 = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 6);
        DonationRequest r2 = saveApprovedRequest(d2, verifiedNgo, "10.00");
        Pickup p2 = savePickup(r2, PickupStatus.IN_PROGRESS, now.plusHours(2));

        CountDownLatch beforeDonationCancelLock3 = new CountDownLatch(1);
        CountDownLatch failPickupCommitted3 = new CountDownLatch(1);
        ExecutorService exec3 = Executors.newFixedThreadPool(2);

        Future<DonationStatus> donationCancelAfterFail = exec3.submit(() -> {
            inspector.armPauseBeforeLockOnTable(
                    Thread.currentThread(), "food_donations", beforeDonationCancelLock3, failPickupCommitted3
            );
            authenticateAs(verifiedProvider);
            try {
                return foodDonationService.cancelDonation(d2.getId()).getStatus();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
        assertTrue(beforeDonationCancelLock3.await(15, TimeUnit.SECONDS));
        Future<PickupStatus> pickupFailFirst = exec3.submit(() -> {
            authenticateAs(verifiedNgo);
            try {
                return pickupService.failPickup(p2.getId(), new PickupStatusReasonRequest("Missed slot")).getStatus();
            } finally {
                failPickupCommitted3.countDown();
                SecurityContextHolder.clearContext();
            }
        });

        assertEquals(PickupStatus.FAILED, pickupFailFirst.get(15, TimeUnit.SECONDS));
        assertEquals(DonationStatus.CANCELLED, donationCancelAfterFail.get(15, TimeUnit.SECONDS));
        exec3.shutdownNow();

        authenticateAs(verifiedNgo);
        assertThrows(PickupConflictException.class, () -> pickupService.schedulePickup(
                r2.getId(), new SchedulePickupRequest(now.plusHours(3), "100 Test Street", null)
        ));
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Scenario G: Pickup @Version increments on PostgreSQL updates and rejects stale overwrites without retry")
    void scenarioG_optimisticLockVersionIncrementsAndRejectsStaleOverwrite() {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 10);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");

        authenticateAs(verifiedNgo);
        PickupResponse scheduled = pickupService.schedulePickup(
                request.getId(), new SchedulePickupRequest(now.plusHours(2), "100 Test Street", null)
        );
        SecurityContextHolder.clearContext();
        assertEquals(0L, pickupRepository.findById(scheduled.getId()).orElseThrow().getVersion());

        authenticateAs(verifiedProvider);
        pickupService.confirmPickup(scheduled.getId());
        SecurityContextHolder.clearContext();
        assertEquals(1L, pickupRepository.findById(scheduled.getId()).orElseThrow().getVersion());

        authenticateAs(verifiedNgo);
        pickupService.reschedulePickup(
                scheduled.getId(), new ReschedulePickupRequest(now.plusHours(4), "Updated window")
        );
        SecurityContextHolder.clearContext();
        assertEquals(2L, pickupRepository.findById(scheduled.getId()).orElseThrow().getVersion());

        // Simulate detached stale entity from version 2 while another transaction updates to version 3
        Pickup staleEntity = pickupRepository.findById(scheduled.getId()).orElseThrow();
        assertEquals(2L, staleEntity.getVersion());

        requiresNewTx().executeWithoutResult(status -> {
            Pickup newer = pickupRepository.findById(scheduled.getId()).orElseThrow();
            newer.setStatusReason("Committed newer state");
            pickupRepository.saveAndFlush(newer);
        });

        staleEntity.setStatusReason("Stale overwrite attempt");
        assertThrows(ObjectOptimisticLockingFailureException.class, () ->
                requiresNewTx().executeWithoutResult(status -> pickupRepository.saveAndFlush(staleEntity))
        );

        Pickup persisted = pickupRepository.findById(scheduled.getId()).orElseThrow();
        assertEquals(3L, persisted.getVersion());
        assertEquals("Committed newer state", persisted.getStatusReason());
    }

    @Test
    @DisplayName("Section 5: Test-only PostgreSQL partial unique index blocks duplicate active pickups while permitting FAILED/CANCELLED replacements")
    void databasePartialUniqueIndexEnforcesSingleActivePickupAndAllowsReplacements() {
        assertTargetDatabaseIsPgTest();
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 10);
        DonationRequest request = saveApprovedRequest(donation, verifiedNgo, "10.00");

        jdbcTemplate.execute(
                "CREATE UNIQUE INDEX IF NOT EXISTS uk_pickups_active_request " +
                "ON pickups (donation_request_id) " +
                "WHERE status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED')"
        );

        try {
            authenticateAs(verifiedNgo);
            PickupResponse p1 = pickupService.schedulePickup(
                    request.getId(), new SchedulePickupRequest(now.plusHours(2), "100 Test Street", "First")
            );
            SecurityContextHolder.clearContext();

            // Bypass service lock and attempt direct duplicate active pickup insert -> PostgreSQL unique violation
            Pickup duplicateActive = new Pickup(
                    request, now.plusHours(3), "100 Test Street", "Bypass", PickupStatus.SCHEDULED, null
            );
            assertThrows(DataIntegrityViolationException.class, () -> pickupRepository.saveAndFlush(duplicateActive));

            // Fail first pickup -> replacement succeeds under partial unique index
            authenticateAs(verifiedNgo);
            pickupService.failPickup(p1.getId(), new PickupStatusReasonRequest("Vehicle failed"));
            PickupResponse p2 = pickupService.schedulePickup(
                    request.getId(), new SchedulePickupRequest(now.plusHours(4), "100 Test Street", "Replacement 1")
            );
            assertEquals(PickupStatus.SCHEDULED, p2.getStatus());

            // Cancel second pickup -> another replacement succeeds under partial unique index
            pickupService.cancelPickup(p2.getId(), new PickupStatusReasonRequest("Schedule changed"));
            PickupResponse p3 = pickupService.schedulePickup(
                    request.getId(), new SchedulePickupRequest(now.plusHours(5), "100 Test Street", "Replacement 2")
            );
            assertEquals(PickupStatus.SCHEDULED, p3.getStatus());
            SecurityContextHolder.clearContext();

            assertEquals(3, pickupRepository.count());
        } finally {
            jdbcTemplate.execute("DROP INDEX IF EXISTS uk_pickups_active_request");
        }
    }
}
