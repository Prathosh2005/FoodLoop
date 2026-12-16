package com.foodloop.backend.request.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.DuplicateResourceException;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.request.dto.CreateDonationRequest;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.InsufficientDonationQuantityException;
import com.foodloop.backend.request.repository.DonationRequestRepository;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Concurrency tests verifying serialized PESSIMISTIC_WRITE lock semantics across
 * simultaneous approval and duplicate-request submission attempts using CountDownLatch
 * barriers (no Thread.sleep).
 */
@ExtendWith(MockitoExtension.class)
class DonationRequestConcurrencyTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-07T12:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);

    @Mock
    private DonationRequestRepository donationRequestRepository;

    @Mock
    private FoodDonationRepository foodDonationRepository;

    @Mock
    private OrganisationRepository organisationRepository;

    private DonationRequestService donationRequestService;
    private Organisation providerOrg;
    private Organisation ngo1;
    private Organisation ngo2;

    @BeforeEach
    void setUp() {
        OrganisationVerificationService verificationService =
                new OrganisationVerificationService(organisationRepository);
        donationRequestService = new DonationRequestService(
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                verificationService,
                FIXED_CLOCK
        );

        providerOrg = createOrg("City Bakery", OrganisationType.PROVIDER);
        ngo1 = createOrg("Helping Hands", OrganisationType.NGO);
        ngo2 = createOrg("Community Rescue", OrganisationType.NGO);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Organisation createOrg(String name, OrganisationType type) {
        UUID id = UUID.randomUUID();
        Organisation org = new Organisation(
                name, type, "Desc", name.toLowerCase().replace(" ", "") + "@example.com",
                "1234567890", "REG-" + id.toString().substring(0, 8), "123 St",
                OrganisationVerificationStatus.VERIFIED
        );
        ReflectionTestUtils.setField(org, "id", id);
        return org;
    }

    private void setSecurityContext(Organisation org) {
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(),
                "user@" + org.getName().toLowerCase().replace(" ", "") + ".org",
                "pwd",
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.ACTIVE,
                org.getId(),
                org.getName(),
                OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    @Test
    @DisplayName("Simultaneous approvals under PESSIMISTIC_WRITE lock cannot over-reserve total donation quantity")
    void concurrentApprovalsCannotExceedTotalQuantity() throws Exception {
        UUID donationId = UUID.randomUUID();
        FoodDonation donation = new FoodDonation(
                "Bulk Rice Trays", "Prepared", FoodCategory.COOKED_MEALS,
                new BigDecimal("20.00"), QuantityUnit.KG,
                FIXED_NOW.minusHours(1), FIXED_NOW.plusHours(4),
                "Warm", "None", true, "123 St",
                DonationStatus.AVAILABLE, providerOrg
        );
        ReflectionTestUtils.setField(donation, "id", donationId);

        UUID req1Id = UUID.randomUUID();
        UUID req2Id = UUID.randomUUID();
        DonationRequest req1 = new DonationRequest(
                donation, ngo1, new BigDecimal("12.00"), QuantityUnit.KG, DonationRequestStatus.PENDING, "m1", null
        );
        ReflectionTestUtils.setField(req1, "id", req1Id);
        DonationRequest req2 = new DonationRequest(
                donation, ngo2, new BigDecimal("12.00"), QuantityUnit.KG, DonationRequestStatus.PENDING, "m2", null
        );
        ReflectionTestUtils.setField(req2, "id", req2Id);

        // Simulate PostgreSQL FOR UPDATE row lock serialization across transactional threads
        ReentrantLock rowLock = new ReentrantLock();
        AtomicReference<BigDecimal> committedApprovedSum = new AtomicReference<>(BigDecimal.ZERO);

        when(organisationRepository.findById(providerOrg.getId())).thenReturn(Optional.of(providerOrg));
        when(donationRequestRepository.findFoodDonationIdById(req1Id)).thenReturn(Optional.of(donationId));
        when(donationRequestRepository.findFoodDonationIdById(req2Id)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenAnswer(inv -> {
            rowLock.lock();
            return Optional.of(donation);
        });
        when(donationRequestRepository.findByIdForUpdate(req1Id)).thenReturn(Optional.of(req1));
        when(donationRequestRepository.findByIdForUpdate(req2Id)).thenReturn(Optional.of(req2));
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId))
                .thenAnswer(inv -> committedApprovedSum.get());
        when(donationRequestRepository.saveAndFlush(any(DonationRequest.class))).thenAnswer(inv -> {
            DonationRequest saved = inv.getArgument(0);
            committedApprovedSum.updateAndGet(cur -> cur.add(saved.getRequestedQuantity()));
            return saved;
        });

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        List<Callable<String>> tasks = List.of(req1Id, req2Id).stream().<Callable<String>>map(id -> () -> {
            setSecurityContext(providerOrg);
            readyLatch.countDown();
            assertTrue(startLatch.await(5, TimeUnit.SECONDS));
            try {
                DonationRequestResponse res = donationRequestService.approveRequest(id);
                return res.getStatus().name();
            } catch (InsufficientDonationQuantityException ex) {
                return "CONFLICT";
            } finally {
                if (rowLock.isHeldByCurrentThread()) {
                    rowLock.unlock();
                }
                SecurityContextHolder.clearContext();
            }
        }).toList();

        List<Future<String>> futures = new ArrayList<>();
        for (Callable<String> task : tasks) {
            futures.add(executor.submit(task));
        }
        assertTrue(readyLatch.await(5, TimeUnit.SECONDS));
        startLatch.countDown();

        List<String> outcomes = new ArrayList<>();
        for (Future<String> future : futures) {
            outcomes.add(future.get(5, TimeUnit.SECONDS));
        }
        executor.shutdownNow();

        assertEquals(1, outcomes.stream().filter("APPROVED"::equals).count());
        assertEquals(1, outcomes.stream().filter("CONFLICT"::equals).count());
        assertEquals(0, new BigDecimal("12.00").compareTo(committedApprovedSum.get()));
    }

    @Test
    @DisplayName("Simultaneous request submissions from same NGO under PESSIMISTIC_WRITE lock prevent duplicate active requests")
    void concurrentDuplicateRequestSubmissionsAreBlocked() throws Exception {
        UUID donationId = UUID.randomUUID();
        FoodDonation donation = new FoodDonation(
                "Fresh Bread", "Bakery", FoodCategory.BAKERY,
                new BigDecimal("20.00"), QuantityUnit.KG,
                FIXED_NOW.minusHours(1), FIXED_NOW.plusHours(4),
                "Dry", "Gluten", true, "123 St",
                DonationStatus.AVAILABLE, providerOrg
        );
        ReflectionTestUtils.setField(donation, "id", donationId);

        ReentrantLock rowLock = new ReentrantLock();
        AtomicReference<Boolean> activeExists = new AtomicReference<>(false);

        when(organisationRepository.findById(ngo1.getId())).thenReturn(Optional.of(ngo1));
        when(organisationRepository.findById(providerOrg.getId())).thenReturn(Optional.of(providerOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenAnswer(inv -> {
            rowLock.lock();
            return Optional.of(donation);
        });
        when(donationRequestRepository.existsByFoodDonationIdAndNgoOrganisationIdAndStatusIn(
                eq(donationId), eq(ngo1.getId()), anyCollection()
        )).thenAnswer(inv -> activeExists.get());
        when(donationRequestRepository.save(any(DonationRequest.class))).thenAnswer(inv -> {
            DonationRequest saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            activeExists.set(true);
            return saved;
        });

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<String> submitTask = () -> {
            setSecurityContext(ngo1);
            readyLatch.countDown();
            assertTrue(startLatch.await(5, TimeUnit.SECONDS));
            try {
                DonationRequestResponse res = donationRequestService.submitDonationRequest(
                        donationId, new CreateDonationRequest(new BigDecimal("5.00"), "Need food")
                );
                return res.getStatus().name();
            } catch (DuplicateResourceException ex) {
                return "DUPLICATE";
            } finally {
                if (rowLock.isHeldByCurrentThread()) {
                    rowLock.unlock();
                }
                SecurityContextHolder.clearContext();
            }
        };

        Future<String> f1 = executor.submit(submitTask);
        Future<String> f2 = executor.submit(submitTask);
        assertTrue(readyLatch.await(5, TimeUnit.SECONDS));
        startLatch.countDown();

        List<String> outcomes = List.of(f1.get(5, TimeUnit.SECONDS), f2.get(5, TimeUnit.SECONDS));
        executor.shutdownNow();

        assertEquals(1, outcomes.stream().filter("PENDING"::equals).count());
        assertEquals(1, outcomes.stream().filter("DUPLICATE"::equals).count());
    }
}
