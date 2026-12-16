package com.foodloop.backend.pickup.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.response.PagedResponse;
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
import com.foodloop.backend.pickup.controller.PickupController;
import com.foodloop.backend.pickup.dto.PickupResponse;
import com.foodloop.backend.pickup.dto.PickupStatusReasonRequest;
import com.foodloop.backend.pickup.dto.PickupSummaryResponse;
import com.foodloop.backend.pickup.dto.ReschedulePickupRequest;
import com.foodloop.backend.pickup.dto.SchedulePickupRequest;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.pickup.exception.PickupNotFoundException;
import com.foodloop.backend.pickup.repository.PickupReferenceIds;
import com.foodloop.backend.pickup.repository.PickupRepository;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.DonationRequestNotFoundException;
import com.foodloop.backend.request.repository.DonationRequestRepository;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PickupServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-08T10:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);

    @Mock
    private PickupRepository pickupRepository;

    @Mock
    private DonationRequestRepository donationRequestRepository;

    @Mock
    private FoodDonationRepository foodDonationRepository;

    @Mock
    private OrganisationRepository organisationRepository;

    private OrganisationVerificationService organisationVerificationService;
    private PickupService pickupService;

    private UUID providerOrgId;
    private UUID ngoOrgId;
    private Organisation verifiedProviderOrg;
    private Organisation verifiedNgoOrg;

    @BeforeEach
    void setUp() {
        organisationVerificationService = new OrganisationVerificationService(organisationRepository);
        pickupService = new PickupService(
                pickupRepository,
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                FIXED_CLOCK
        );

        providerOrgId = UUID.randomUUID();
        verifiedProviderOrg = createOrg(
                providerOrgId, "City Bakery", OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED
        );

        ngoOrgId = UUID.randomUUID();
        verifiedNgoOrg = createOrg(
                ngoOrgId, "Helping Hands NGO", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Organisation createOrg(
            UUID id,
            String name,
            OrganisationType type,
            OrganisationVerificationStatus status
    ) {
        Organisation org = new Organisation(
                name, type, "Desc", name.toLowerCase().replace(" ", "") + "@example.com",
                "1234567890", "REG-" + id.toString().substring(0, 8), "123 Main St", status
        );
        ReflectionTestUtils.setField(org, "id", id);
        return org;
    }

    private void authenticateAs(
            UUID orgId,
            UserRole role,
            UserStatus userStatus,
            OrganisationVerificationStatus orgStatus
    ) {
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(),
                "user@example.com",
                "pwd",
                role,
                userStatus,
                orgId,
                orgId != null ? "Org" : null,
                orgStatus,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    private FoodDonation createDonation(
            UUID donationId,
            Organisation provider,
            DonationStatus status,
            LocalDateTime availableUntil
    ) {
        FoodDonation donation = new FoodDonation(
                "Fresh Bread Loaves",
                "Unsold loaves",
                FoodCategory.BAKERY,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                FIXED_NOW.minusHours(1),
                availableUntil,
                "Keep dry",
                "Gluten",
                true,
                "123 Bakery Lane",
                status,
                provider
        );
        ReflectionTestUtils.setField(donation, "id", donationId);
        return donation;
    }

    private DonationRequest createRequest(
            UUID requestId,
            FoodDonation donation,
            Organisation ngo,
            DonationRequestStatus status
    ) {
        DonationRequest request = new DonationRequest(
                donation, ngo, new BigDecimal("10.00"), QuantityUnit.KG, status, "For kitchen", null
        );
        ReflectionTestUtils.setField(request, "id", requestId);
        return request;
    }

    private Pickup createPickup(UUID pickupId, DonationRequest request, PickupStatus status) {
        Pickup pickup = new Pickup(
                request,
                FIXED_NOW.plusHours(2),
                "123 Bakery Lane",
                "Loading dock 1"
        );
        if (status == PickupStatus.CONFIRMED) {
            pickup.transitionStatus(PickupStatus.CONFIRMED);
        } else if (status == PickupStatus.IN_PROGRESS) {
            pickup.transitionStatus(PickupStatus.CONFIRMED);
            pickup.transitionStatus(PickupStatus.IN_PROGRESS);
        } else if (status == PickupStatus.CANCELLED || status == PickupStatus.FAILED) {
            pickup.transitionStatus(status);
        } else if (status != PickupStatus.SCHEDULED) {
            throw new IllegalArgumentException("Unsupported initial test status: " + status);
        }
        ReflectionTestUtils.setField(pickup, "id", pickupId);
        return pickup;
    }

    private PickupReferenceIds createReferenceIds(UUID requestId, UUID donationId) {
        return new PickupReferenceIds() {
            @Override
            public UUID getDonationRequestId() {
                return requestId;
            }

            @Override
            public UUID getFoodDonationId() {
                return donationId;
            }
        };
    }

    // --- Scheduling Tests ---

    @Test
    @DisplayName("Verified NGO schedules pickup for APPROVED request using canonical FoodDonation -> DonationRequest lock order")
    void verifiedNgoSchedulesApprovedRequestWithCanonicalLockOrder() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.FULLY_RESERVED, FIXED_NOW.plusHours(6)
        );
        DonationRequest approvedRequest = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(donationRequestRepository.findFoodDonationIdById(requestId)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(approvedRequest));
        when(pickupRepository.existsByDonationRequestIdAndStatusIn(requestId, PickupStatus.getBlockingStatuses()))
                .thenReturn(false);
        when(pickupRepository.save(any(Pickup.class))).thenAnswer(inv -> {
            Pickup p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", UUID.randomUUID());
            return p;
        });

        SchedulePickupRequest payload = new SchedulePickupRequest(
                FIXED_NOW.plusHours(3), "123 Bakery Lane", "Use side entrance"
        );
        PickupResponse response = pickupService.schedulePickup(requestId, payload);

        assertNotNull(response.getId());
        assertEquals(PickupStatus.SCHEDULED, response.getStatus());
        assertEquals(requestId, response.getDonationRequestId());
        assertEquals(donationId, response.getFoodDonationId());
        assertEquals(ngoOrgId, response.getNgoOrganisationId());
        assertEquals(providerOrgId, response.getProviderOrganisationId());

        InOrder lockOrder = inOrder(donationRequestRepository, foodDonationRepository);
        lockOrder.verify(donationRequestRepository).findFoodDonationIdById(requestId);
        lockOrder.verify(foodDonationRepository).findByIdForUpdate(donationId);
        lockOrder.verify(donationRequestRepository).findByIdForUpdate(requestId);
        verify(donationRequestRepository, never()).findByIdWithDetails(any());
    }

    @Test
    @DisplayName("Scheduling rejects non-NGO, unverified NGO, inactive/locked, PLATFORM_ADMIN, org-less, and unauthenticated users")
    void schedulingEnforcesSecurityAndVerification() {
        UUID requestId = UUID.randomUUID();
        SchedulePickupRequest payload = new SchedulePickupRequest(FIXED_NOW.plusHours(2), "123 St", null);

        SecurityContextHolder.clearContext();
        assertThrows(AuthenticationCredentialsNotFoundException.class,
                () -> pickupService.schedulePickup(requestId, payload));

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED, OrganisationVerificationStatus.VERIFIED);
        assertThrows(LockedException.class, () -> pickupService.schedulePickup(requestId, payload));

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE, OrganisationVerificationStatus.VERIFIED);
        assertThrows(DisabledException.class, () -> pickupService.schedulePickup(requestId, payload));

        authenticateAs(ngoOrgId, UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        assertThrows(AccessDeniedException.class, () -> pickupService.schedulePickup(requestId, payload));

        authenticateAs(null, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, null);
        assertThrows(AccessDeniedException.class, () -> pickupService.schedulePickup(requestId, payload));

        // PROVIDER cannot schedule
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        assertThrows(AccessDeniedException.class, () -> pickupService.schedulePickup(requestId, payload));

        // Unverified NGO
        UUID pendingNgoId = UUID.randomUUID();
        Organisation pendingNgo = createOrg(
                pendingNgoId, "Pending NGO", OrganisationType.NGO, OrganisationVerificationStatus.PENDING
        );
        authenticateAs(pendingNgoId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.PENDING);
        when(organisationRepository.findById(pendingNgoId)).thenReturn(Optional.of(pendingNgo));
        assertThrows(AccessDeniedException.class, () -> pickupService.schedulePickup(requestId, payload));

        verify(pickupRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scheduling rejects non-APPROVED requests, unverified providers, expired/unavailable donations, invalid times, and duplicate blocking pickups")
    void schedulingEnforcesDomainAndDuplicateRules() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        SchedulePickupRequest validPayload = new SchedulePickupRequest(FIXED_NOW.plusHours(2), "123 St", null);

        // 1. Non-APPROVED request
        FoodDonation activeDonation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        DonationRequest pendingRequest = createRequest(
                requestId, activeDonation, verifiedNgoOrg, DonationRequestStatus.PENDING
        );
        when(donationRequestRepository.findFoodDonationIdById(requestId)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(activeDonation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(pendingRequest));

        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.schedulePickup(requestId, validPayload));

        // 2. Cancelled parent donation -> 409 PickupConflictException
        FoodDonation cancelledDonation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.CANCELLED, FIXED_NOW.plusHours(5)
        );
        DonationRequest approvedRequest = createRequest(
                requestId, cancelledDonation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        when(donationRequestRepository.findFoodDonationIdById(requestId)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(cancelledDonation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(approvedRequest));

        assertThrows(PickupConflictException.class,
                () -> pickupService.schedulePickup(requestId, validPayload));

        // 3. Expired donation -> 400 InvalidPickupOperationException
        FoodDonation expiredDonation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.minusMinutes(5)
        );
        approvedRequest.setFoodDonation(expiredDonation);
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(expiredDonation));
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.schedulePickup(requestId, validPayload));

        // 4. Unverified provider -> 400 InvalidPickupOperationException
        Organisation suspendedProvider = createOrg(
                providerOrgId, "Suspended Bakery", OrganisationType.PROVIDER, OrganisationVerificationStatus.SUSPENDED
        );
        FoodDonation activeAgain = createDonation(
                donationId, suspendedProvider, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        approvedRequest.setFoodDonation(activeAgain);
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(activeAgain));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(suspendedProvider));
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.schedulePickup(requestId, validPayload));

        // Restore verified provider for time & duplicate checks
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        activeAgain.setProviderOrganisation(verifiedProviderOrg);

        // 5. Past pickup time and pickup time after availableUntil
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.schedulePickup(requestId, new SchedulePickupRequest(FIXED_NOW, "123 St", null)));
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.schedulePickup(requestId, new SchedulePickupRequest(FIXED_NOW.plusHours(6), "123 St", null)));

        // 6. Duplicate blocking pickup -> 409 PickupConflictException
        when(pickupRepository.existsByDonationRequestIdAndStatusIn(requestId, PickupStatus.getBlockingStatuses()))
                .thenReturn(true);
        assertThrows(PickupConflictException.class,
                () -> pickupService.schedulePickup(requestId, validPayload));

        verify(pickupRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scheduling permits replacement pickup when previous pickup was CANCELLED or FAILED")
    void schedulingPermitsReplacementAfterCancelledOrFailed() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        DonationRequest approvedRequest = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(donationRequestRepository.findFoodDonationIdById(requestId)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(approvedRequest));
        // Blocking set excludes CANCELLED and FAILED, so exists returns false
        when(pickupRepository.existsByDonationRequestIdAndStatusIn(requestId, PickupStatus.getBlockingStatuses()))
                .thenReturn(false);
        when(pickupRepository.save(any(Pickup.class))).thenAnswer(inv -> {
            Pickup p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", UUID.randomUUID());
            return p;
        });

        PickupResponse replacement = pickupService.schedulePickup(
                requestId, new SchedulePickupRequest(FIXED_NOW.plusHours(3), "123 Bakery Lane", null)
        );
        assertEquals(PickupStatus.SCHEDULED, replacement.getStatus());
    }

    // --- State Transitions & Lock Ordering Tests ---

    @Test
    @DisplayName("Provider confirms SCHEDULED pickup using canonical FoodDonation -> DonationRequest -> Pickup lock order")
    void providerConfirmsScheduledPickup() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID pickupId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        DonationRequest request = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        Pickup pickup = createPickup(pickupId, request, PickupStatus.SCHEDULED);

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(pickupRepository.findReferenceIdsById(pickupId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(pickupId)).thenReturn(Optional.of(pickup));
        when(pickupRepository.save(any(Pickup.class))).thenAnswer(inv -> inv.getArgument(0));

        PickupResponse response = pickupService.confirmPickup(pickupId);
        assertEquals(PickupStatus.CONFIRMED, response.getStatus());

        InOrder order = inOrder(pickupRepository, foodDonationRepository, donationRequestRepository);
        order.verify(pickupRepository).findReferenceIdsById(pickupId);
        order.verify(foodDonationRepository).findByIdForUpdate(donationId);
        order.verify(donationRequestRepository).findByIdForUpdate(requestId);
        order.verify(pickupRepository).findByIdForUpdate(pickupId);
        verify(pickupRepository, never()).findByIdWithDetails(any());
    }

    @Test
    @DisplayName("NGO reschedules CONFIRMED pickup back to SCHEDULED requiring provider reconfirmation")
    void ngoReschedulesConfirmedPickupToScheduled() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID pickupId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(8)
        );
        DonationRequest request = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        Pickup confirmedPickup = createPickup(pickupId, request, PickupStatus.CONFIRMED);

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(pickupRepository.findReferenceIdsById(pickupId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(pickupId)).thenReturn(Optional.of(confirmedPickup));
        when(pickupRepository.save(any(Pickup.class))).thenAnswer(inv -> inv.getArgument(0));

        LocalDateTime revisedTime = FIXED_NOW.plusHours(5);
        PickupResponse response = pickupService.reschedulePickup(
                pickupId, new ReschedulePickupRequest(revisedTime, "Vehicle delayed")
        );

        assertEquals(PickupStatus.SCHEDULED, response.getStatus());
        assertEquals(revisedTime, response.getScheduledPickupAt());
        assertEquals("Vehicle delayed", response.getStatusReason());

        // Attempting to start now (while back in SCHEDULED) fails until provider reconfirms
        assertThrows(InvalidPickupOperationException.class, () -> pickupService.startPickup(pickupId));
    }

    @Test
    @DisplayName("NGO starts CONFIRMED pickup -> IN_PROGRESS, and cannot start SCHEDULED pickup")
    void ngoStartsConfirmedPickup() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID pickupId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        DonationRequest request = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        Pickup confirmedPickup = createPickup(pickupId, request, PickupStatus.CONFIRMED);

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(pickupRepository.findReferenceIdsById(pickupId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(pickupId)).thenReturn(Optional.of(confirmedPickup));
        when(pickupRepository.save(any(Pickup.class))).thenAnswer(inv -> inv.getArgument(0));

        PickupResponse response = pickupService.startPickup(pickupId);
        assertEquals(PickupStatus.IN_PROGRESS, response.getStatus());
    }

    @Test
    @DisplayName("Either participant can cancel (SCHEDULED/CONFIRMED) or fail (SCHEDULED/CONFIRMED/IN_PROGRESS) without altering approved quantity")
    void participantsCanCancelOrFailWithoutReleasingQuantity() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.FULLY_RESERVED, FIXED_NOW.plusHours(5)
        );
        DonationRequest request = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        BigDecimal initialApprovedQty = request.getRequestedQuantity();

        // Provider cancels CONFIRMED pickup
        UUID cancelId = UUID.randomUUID();
        Pickup confirmed = createPickup(cancelId, request, PickupStatus.CONFIRMED);
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(pickupRepository.findReferenceIdsById(cancelId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(cancelId)).thenReturn(Optional.of(confirmed));
        when(pickupRepository.save(any(Pickup.class))).thenAnswer(inv -> inv.getArgument(0));

        PickupResponse cancelled = pickupService.cancelPickup(
                cancelId, new PickupStatusReasonRequest("Kitchen closed early")
        );
        assertEquals(PickupStatus.CANCELLED, cancelled.getStatus());
        assertEquals("Kitchen closed early", cancelled.getStatusReason());
        assertEquals(DonationRequestStatus.APPROVED, request.getStatus());
        assertEquals(initialApprovedQty, request.getRequestedQuantity());
        assertEquals(DonationStatus.FULLY_RESERVED, donation.getStatus());

        // NGO marks IN_PROGRESS pickup as FAILED
        UUID failId = UUID.randomUUID();
        Pickup inProgress = createPickup(failId, request, PickupStatus.IN_PROGRESS);
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(pickupRepository.findReferenceIdsById(failId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(pickupRepository.findByIdForUpdate(failId)).thenReturn(Optional.of(inProgress));

        PickupResponse failed = pickupService.failPickup(failId, new PickupStatusReasonRequest("Refrigeration issue"));
        assertEquals(PickupStatus.FAILED, failed.getStatus());
        assertEquals(DonationRequestStatus.APPROVED, request.getStatus());
        assertEquals(initialApprovedQty, request.getRequestedQuantity());

        // IN_PROGRESS cannot be cancelled
        UUID inProgCancelId = UUID.randomUUID();
        Pickup inProg = createPickup(inProgCancelId, request, PickupStatus.IN_PROGRESS);
        when(pickupRepository.findReferenceIdsById(inProgCancelId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(pickupRepository.findByIdForUpdate(inProgCancelId)).thenReturn(Optional.of(inProg));
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.cancelPickup(inProgCancelId, new PickupStatusReasonRequest("Too late")));
    }

    @Test
    @DisplayName("Rejects invalid actors (NGO confirm, Provider reschedule/start), blank reasons, and cross-org access (404)")
    void rejectsInvalidActorsBlankReasonsAndCrossOrgAccess() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID pickupId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        DonationRequest request = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        Pickup pickup = createPickup(pickupId, request, PickupStatus.CONFIRMED);

        // NGO cannot confirm
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        assertThrows(AccessDeniedException.class, () -> pickupService.confirmPickup(pickupId));

        // Blank cancel/fail reasons rejected
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.cancelPickup(pickupId, new PickupStatusReasonRequest("   ")));
        assertThrows(InvalidPickupOperationException.class,
                () -> pickupService.failPickup(pickupId, null));

        // Provider cannot reschedule or start
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        assertThrows(AccessDeniedException.class,
                () -> pickupService.reschedulePickup(pickupId, new ReschedulePickupRequest(FIXED_NOW.plusHours(3), null)));
        assertThrows(AccessDeniedException.class, () -> pickupService.startPickup(pickupId));

        // Third-party NGO receives 404 on detail / actions
        UUID otherNgoId = UUID.randomUUID();
        Organisation otherNgo = createOrg(
                otherNgoId, "Third Party NGO", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED
        );
        authenticateAs(otherNgoId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(otherNgoId)).thenReturn(Optional.of(otherNgo));
        when(pickupRepository.findByIdWithDetails(pickupId)).thenReturn(Optional.of(pickup));
        when(pickupRepository.findReferenceIdsById(pickupId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(pickupId)).thenReturn(Optional.of(pickup));

        assertThrows(PickupNotFoundException.class, () -> pickupService.getPickupById(pickupId));
        assertThrows(PickupNotFoundException.class,
                () -> pickupService.cancelPickup(pickupId, new PickupStatusReasonRequest("Not mine")));
    }

    @Test
    @DisplayName("Missing scalar preflight IDs retain 404 behaviour and locked entities govern validation")
    void scalarPreflightMissingReturns404AndLockedEntitiesGovernValidation() {
        UUID missingRequestId = UUID.randomUUID();
        UUID missingPickupId = UUID.randomUUID();

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(donationRequestRepository.findFoodDonationIdById(missingRequestId)).thenReturn(Optional.empty());
        assertThrows(DonationRequestNotFoundException.class,
                () -> pickupService.schedulePickup(missingRequestId, new SchedulePickupRequest(FIXED_NOW.plusHours(2), "123 St", null)));

        when(pickupRepository.findReferenceIdsById(missingPickupId)).thenReturn(Optional.empty());
        assertThrows(PickupNotFoundException.class,
                () -> pickupService.cancelPickup(missingPickupId, new PickupStatusReasonRequest("Missing pickup")));

        verify(foodDonationRepository, never()).findByIdForUpdate(any());
        verify(pickupRepository, never()).save(any());

        // Locked entity state governs confirmPickup without reading findByIdWithDetails
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID pickupId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        DonationRequest approvedRequest = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        Pickup alreadyCancelledPickup = createPickup(pickupId, approvedRequest, PickupStatus.CANCELLED);

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(pickupRepository.findReferenceIdsById(pickupId)).thenReturn(Optional.of(createReferenceIds(requestId, donationId)));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(approvedRequest));
        when(pickupRepository.findByIdForUpdate(pickupId)).thenReturn(Optional.of(alreadyCancelledPickup));

        assertThrows(InvalidPickupOperationException.class, () -> pickupService.confirmPickup(pickupId));
        verify(pickupRepository, never()).findByIdWithDetails(pickupId);

        // Association mismatch between locked Pickup and locked DonationRequest throws 409 PickupConflictException
        DonationRequest otherRequest = createRequest(
                UUID.randomUUID(), donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        Pickup mismatchedPickup = createPickup(pickupId, otherRequest, PickupStatus.SCHEDULED);
        when(pickupRepository.findByIdForUpdate(pickupId)).thenReturn(Optional.of(mismatchedPickup));
        assertThrows(PickupConflictException.class, () -> pickupService.confirmPickup(pickupId));
    }

    @Test
    @DisplayName("Listings scope by organisation, apply DB status filter, and enforce pagination bounds")
    void listingsScopeAndPaginationRules() {
        UUID donationId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, FIXED_NOW.plusHours(5)
        );
        DonationRequest request = createRequest(
                requestId, donation, verifiedNgoOrg, DonationRequestStatus.APPROVED
        );
        Pickup pickup = createPickup(UUID.randomUUID(), request, PickupStatus.SCHEDULED);

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(pickupRepository.findByDonationRequestNgoOrganisationIdAndStatus(
                eq(ngoOrgId), eq(PickupStatus.SCHEDULED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(pickup)));

        PagedResponse<PickupSummaryResponse> ngoPage = pickupService.getMyNgoPickups(PickupStatus.SCHEDULED, 0, 20);
        assertEquals(1, ngoPage.getContent().size());
        assertThrows(IllegalArgumentException.class, () -> pickupService.getMyNgoPickups(null, -1, 20));
        assertThrows(IllegalArgumentException.class, () -> pickupService.getMyNgoPickups(null, 0, 51));

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(pickupRepository.findByDonationRequestFoodDonationProviderOrganisationId(
                eq(providerOrgId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(pickup)));

        PagedResponse<PickupSummaryResponse> providerPage = pickupService.getMyProviderPickups(null, 0, 20);
        assertEquals(1, providerPage.getContent().size());
    }

    @Test
    @DisplayName("No Module 5 service method or controller endpoint exposes pickup completion")
    void noModule5CompletionOperationExists() {
        List<String> serviceMethods = Arrays.stream(PickupService.class.getDeclaredMethods())
                .map(Method::getName)
                .toList();
        assertFalse(serviceMethods.stream().anyMatch(name -> name.toLowerCase().contains("complete")));

        List<String> controllerMethods = Arrays.stream(PickupController.class.getDeclaredMethods())
                .map(Method::getName)
                .toList();
        assertFalse(controllerMethods.stream().anyMatch(name -> name.toLowerCase().contains("complete")));
    }
}
