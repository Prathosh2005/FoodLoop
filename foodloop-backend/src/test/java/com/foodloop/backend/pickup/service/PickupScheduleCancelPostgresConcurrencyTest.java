package com.foodloop.backend.pickup.service;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.pickup.dto.PickupResponse;
import com.foodloop.backend.pickup.dto.SchedulePickupRequest;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.request.entity.DonationRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Opt-in PostgreSQL concurrency integration test verifying the race between
 * {@link PickupService#schedulePickup} and {@link com.foodloop.backend.donation.service.FoodDonationService#cancelDonation}.
 * Run with {@code -Dfoodloop.postgres.integration=true}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class PickupScheduleCancelPostgresConcurrencyTest extends PickupPostgresTestSupport {

    @Test
    @DisplayName("Deterministic interleaving: schedulePickup sees post-cancel CANCELLED FoodDonation after scalar preflight and rejects with 409")
    void schedulePickupRejectsCancelledDonationCommittedAfterScalarPreflight() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 6);
        DonationRequest approvedRequest = saveApprovedRequest(donation, verifiedNgo, "10.00");

        inspector.reset();

        CountDownLatch preflightDoneBeforeDonationLock = new CountDownLatch(1);
        CountDownLatch cancelCommittedLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<String> ngoScheduleTask = () -> {
            inspector.armPauseBeforeLockOnTable(
                    Thread.currentThread(),
                    "food_donations",
                    preflightDoneBeforeDonationLock,
                    cancelCommittedLatch
            );
            authenticateAs(verifiedNgo);
            try {
                PickupResponse response = pickupService.schedulePickup(
                        approvedRequest.getId(),
                        new SchedulePickupRequest(now.plusHours(2), "100 Test Street", "Dock A")
                );
                return "SCHEDULED:" + response.getId();
            } catch (PickupConflictException ex) {
                return "CONFLICT";
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<String> ngoFuture = executor.submit(ngoScheduleTask);
        assertTrue(preflightDoneBeforeDonationLock.await(15, TimeUnit.SECONDS),
                "NGO thread did not reach FoodDonation lock acquisition");

        Future<DonationStatus> providerFuture = executor.submit(() -> {
            authenticateAs(verifiedProvider);
            try {
                return foodDonationService.cancelDonation(donation.getId()).getStatus();
            } finally {
                cancelCommittedLatch.countDown();
                SecurityContextHolder.clearContext();
            }
        });

        DonationStatus providerResult = providerFuture.get(15, TimeUnit.SECONDS);
        String ngoResult = ngoFuture.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertEquals(DonationStatus.CANCELLED, providerResult);
        assertEquals("CONFLICT", ngoResult,
                "schedulePickup must observe committed CANCELLED status from findByIdForUpdate and throw PickupConflictException");

        assertEquals(0, pickupRepository.count(), "No pickup may be persisted for a cancelled donation");
        FoodDonation reloadedDonation = foodDonationRepository.findById(donation.getId()).orElseThrow();
        assertEquals(DonationStatus.CANCELLED, reloadedDonation.getStatus());

        List<String> sqls = inspector.getStatements().stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .toList();
        assertTrue(sqls.stream().anyMatch(s -> s.contains("from donation_requests") && !s.contains("join food_donations")),
                "Expected scalar preflight query without joining food_donations, SQL: " + sqls);
    }

    @Test
    @DisplayName("Concurrent schedulePickup and cancelDonation serialize mutually exclusively in PostgreSQL")
    void concurrentSchedulePickupAndCancelDonationNeverProduceCancelledDonationWithActivePickup() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = saveDonation(verifiedProvider, DonationStatus.AVAILABLE, now, 6);
        DonationRequest approvedRequest = saveApprovedRequest(donation, verifiedNgo, "15.00");

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> scheduleFuture = executor.submit(() -> {
            authenticateAs(verifiedNgo);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                pickupService.schedulePickup(
                        approvedRequest.getId(),
                        new SchedulePickupRequest(now.plusHours(2), "100 Test Street", null)
                );
                return "SCHEDULED";
            } catch (PickupConflictException ex) {
                return "CONFLICT";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        Future<String> cancelFuture = executor.submit(() -> {
            authenticateAs(verifiedProvider);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                foodDonationService.cancelDonation(donation.getId());
                return "CANCELLED";
            } catch (PickupConflictException ex) {
                return "CONFLICT";
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        String scheduleOutcome = scheduleFuture.get(15, TimeUnit.SECONDS);
        String cancelOutcome = cancelFuture.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();

        boolean scheduleWon = "SCHEDULED".equals(scheduleOutcome) && "CONFLICT".equals(cancelOutcome);
        boolean cancelWon = "CONFLICT".equals(scheduleOutcome) && "CANCELLED".equals(cancelOutcome);
        assertTrue(scheduleWon || cancelWon,
                "Expected mutually exclusive outcomes, got schedule=" + scheduleOutcome + ", cancel=" + cancelOutcome);

        FoodDonation reloadedDonation = foodDonationRepository.findById(donation.getId()).orElseThrow();
        List<Pickup> pickups = pickupRepository.findAll();
        if (scheduleWon) {
            assertEquals(DonationStatus.AVAILABLE, reloadedDonation.getStatus());
            assertEquals(1, pickups.size());
            assertEquals(PickupStatus.SCHEDULED, pickups.get(0).getStatus());
        } else {
            assertEquals(DonationStatus.CANCELLED, reloadedDonation.getStatus());
            assertTrue(pickups.isEmpty());
        }
    }
}
