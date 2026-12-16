package com.foodloop.backend.donation.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.donation.dto.CreateFoodDonationRequest;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.dto.UpdateFoodDonationRequest;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.exception.InvalidDonationOperationException;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.notification.service.NotificationService;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.pickup.repository.PickupRepository;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FoodDonationServiceTest {

    @Mock
    private FoodDonationRepository foodDonationRepository;

    @Mock
    private OrganisationRepository organisationRepository;

    @Mock
    private PickupRepository pickupRepository;

    @Mock
    private DonationRequestRepository donationRequestRepository;

    @Mock
    private NotificationService notificationService;

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-03T12:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);

    private OrganisationVerificationService organisationVerificationService;
    private FoodDonationService foodDonationService;

    private UUID providerOrgId;
    private Organisation verifiedProviderOrg;

    @BeforeEach
    void setUp() {
        organisationVerificationService = new OrganisationVerificationService(organisationRepository);
        foodDonationService = new FoodDonationService(
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                pickupRepository,
                donationRequestRepository,
                notificationService,
                FIXED_CLOCK
        );

        providerOrgId = UUID.randomUUID();
        verifiedProviderOrg = createOrganisation(
                providerOrgId,
                "Fresh Market",
                OrganisationType.PROVIDER,
                OrganisationVerificationStatus.VERIFIED
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Organisation createOrganisation(
            UUID id,
            String name,
            OrganisationType type,
            OrganisationVerificationStatus verificationStatus
    ) {
        Organisation org = new Organisation(
                name,
                type,
                "Description",
                name.toLowerCase().replace(" ", "") + "@example.com",
                "1234567890",
                "REG-" + id.toString().substring(0, 8),
                "123 Market St",
                verificationStatus
        );
        ReflectionTestUtils.setField(org, "id", id);
        return org;
    }

    private void authenticateAs(UUID orgId, UserRole role, OrganisationVerificationStatus orgStatus) {
        authenticateAs(orgId, role, UserStatus.ACTIVE, orgStatus);
    }

    private void authenticateAs(
            UUID orgId,
            UserRole role,
            UserStatus userStatus,
            OrganisationVerificationStatus orgStatus
    ) {
        CustomUserDetails userDetails = new CustomUserDetails(
                UUID.randomUUID(),
                "user@example.com",
                "encoded-pwd",
                role,
                userStatus,
                orgId,
                orgId != null ? "Org Name" : null,
                orgStatus,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                userDetails,
                null,
                userDetails.getAuthorities()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private CreateFoodDonationRequest validCreateRequest(Boolean foodSafetyConfirmed) {
        return new CreateFoodDonationRequest(
                "Fresh Bakery Loaves",
                "Unsold sourdough loaves from today",
                FoodCategory.BAKERY,
                new BigDecimal("15.50"),
                QuantityUnit.KG,
                FIXED_NOW.minusHours(1),
                FIXED_NOW.plusHours(5),
                "Keep in dry cool place",
                "Contains wheat/gluten",
                foodSafetyConfirmed,
                "123 Market St"
        );
    }

    private UpdateFoodDonationRequest validUpdateRequest() {
        return new UpdateFoodDonationRequest(
                "Updated Bakery Loaves",
                "Updated description",
                FoodCategory.BAKERY,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                FIXED_NOW.minusHours(1),
                FIXED_NOW.plusHours(6),
                "Refrigerate if needed",
                "Contains gluten",
                true,
                "456 New St"
        );
    }

    private FoodDonation createDonationEntity(
            UUID donationId,
            Organisation owner,
            DonationStatus status,
            Boolean foodSafetyConfirmed,
            LocalDateTime availableUntil
    ) {
        LocalDateTime preparedAt = availableUntil.minusHours(4);
        FoodDonation donation = new FoodDonation(
                "Fresh Bakery Loaves",
                "Unsold sourdough loaves",
                FoodCategory.BAKERY,
                new BigDecimal("15.50"),
                QuantityUnit.KG,
                preparedAt,
                availableUntil,
                "Keep dry",
                "Gluten",
                foodSafetyConfirmed,
                "123 Market St",
                status,
                owner
        );
        ReflectionTestUtils.setField(donation, "id", donationId);
        return donation;
    }

    @Test
    @DisplayName("Should create donation in DRAFT status for authenticated PROVIDER organisation")
    void shouldCreateDonationSuccessfully() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.save(any(FoodDonation.class))).thenAnswer(invocation -> {
            FoodDonation saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        FoodDonationResponse response = foodDonationService.createDonation(validCreateRequest(true));

        assertNotNull(response);
        assertNotNull(response.getId());
        assertEquals("Fresh Bakery Loaves", response.getTitle());
        assertEquals(DonationStatus.DRAFT, response.getStatus());
        assertEquals(providerOrgId, response.getProviderOrganisationId());
        assertEquals("Fresh Market", response.getProviderOrganisationName());
        verify(foodDonationRepository).save(any(FoodDonation.class));
    }

    @Test
    @DisplayName("Should reject donation creation by NGO user with AccessDeniedException")
    void shouldRejectNgoCreatingDonation() {
        UUID ngoOrgId = UUID.randomUUID();
        Organisation ngoOrg = createOrganisation(
                ngoOrgId,
                "Helping Hands NGO",
                OrganisationType.NGO,
                OrganisationVerificationStatus.VERIFIED
        );
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(ngoOrg));

        assertThrows(
                AccessDeniedException.class,
                () -> foodDonationService.createDonation(validCreateRequest(true))
        );
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject user without organisation with AccessDeniedException")
    void shouldRejectUserWithoutOrganisation() {
        authenticateAs(null, UserRole.PLATFORM_ADMIN, null);

        assertThrows(
                AccessDeniedException.class,
                () -> foodDonationService.createDonation(validCreateRequest(true))
        );
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject unauthenticated call with AuthenticationCredentialsNotFoundException")
    void shouldRejectUnauthenticatedCall() {
        SecurityContextHolder.clearContext();

        assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> foodDonationService.getMyDonations()
        );
    }

    @Test
    @DisplayName("Should retrieve donations belonging only to authenticated organisation")
    void shouldGetMyDonations() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_MEMBER, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        FoodDonation d1 = createDonationEntity(
                UUID.randomUUID(),
                verifiedProviderOrg,
                DonationStatus.DRAFT,
                true,
                FIXED_NOW.plusHours(4)
        );
        when(foodDonationRepository.findByProviderOrganisationId(providerOrgId)).thenReturn(List.of(d1));

        List<FoodDonationResponse> result = foodDonationService.getMyDonations();

        assertEquals(1, result.size());
        assertEquals(d1.getId(), result.get(0).getId());
        assertEquals(providerOrgId, result.get(0).getProviderOrganisationId());
    }

    @Test
    @DisplayName("Should forbid accessing another organisation's donation")
    void shouldForbidAccessingAnotherOrganisationDonation() {
        UUID otherOrgId = UUID.randomUUID();
        Organisation otherOrg = createOrganisation(
                otherOrgId,
                "Other Bakery",
                OrganisationType.PROVIDER,
                OrganisationVerificationStatus.VERIFIED
        );
        UUID donationId = UUID.randomUUID();
        FoodDonation otherDonation = createDonationEntity(
                donationId,
                otherOrg,
                DonationStatus.DRAFT,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(otherDonation));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(otherDonation));

        assertThrows(AccessDeniedException.class, () -> foodDonationService.getDonationById(donationId));
        assertThrows(AccessDeniedException.class, () -> foodDonationService.updateDonation(donationId, validUpdateRequest()));
        assertThrows(AccessDeniedException.class, () -> foodDonationService.publishDonation(donationId));
        assertThrows(AccessDeniedException.class, () -> foodDonationService.cancelDonation(donationId));
    }

    @Test
    @DisplayName("Should throw FoodDonationNotFoundException when donation does not exist")
    void shouldThrowNotFoundForMissingDonation() {
        UUID missingId = UUID.randomUUID();
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThrows(FoodDonationNotFoundException.class, () -> foodDonationService.getDonationById(missingId));
    }

    @Test
    @DisplayName("Should update DRAFT donation successfully")
    void shouldUpdateDraftDonationSuccessfully() {
        UUID donationId = UUID.randomUUID();
        FoodDonation draftDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.DRAFT,
                false,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(draftDonation));
        when(foodDonationRepository.save(any(FoodDonation.class))).thenAnswer(inv -> inv.getArgument(0));

        FoodDonationResponse response = foodDonationService.updateDonation(donationId, validUpdateRequest());

        assertEquals("Updated Bakery Loaves", response.getTitle());
        assertEquals(new BigDecimal("20.00"), response.getQuantity());
        assertTrue(response.getFoodSafetyConfirmed());
        assertEquals(DonationStatus.DRAFT, response.getStatus());
    }

    @Test
    @DisplayName("Should reject updating non-DRAFT donation")
    void shouldRejectUpdatingNonDraftDonation() {
        UUID donationId = UUID.randomUUID();
        FoodDonation availableDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.AVAILABLE,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(availableDonation));

        assertThrows(
                InvalidDonationOperationException.class,
                () -> foodDonationService.updateDonation(donationId, validUpdateRequest())
        );
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should publish eligible DRAFT donation for VERIFIED provider organisation")
    void shouldPublishDonationSuccessfully() {
        UUID donationId = UUID.randomUUID();
        FoodDonation draftDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.DRAFT,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(draftDonation));
        when(foodDonationRepository.save(any(FoodDonation.class))).thenAnswer(inv -> inv.getArgument(0));

        FoodDonationResponse response = foodDonationService.publishDonation(donationId);

        assertEquals(DonationStatus.AVAILABLE, response.getStatus());
        verify(foodDonationRepository).save(draftDonation);
    }

    @Test
    @DisplayName("Should reject publishing donation for PENDING, REJECTED, or SUSPENDED organisation")
    void shouldRejectPublishingForUnverifiedOrganisation() {
        for (OrganisationVerificationStatus status : List.of(
                OrganisationVerificationStatus.PENDING,
                OrganisationVerificationStatus.REJECTED,
                OrganisationVerificationStatus.SUSPENDED
        )) {
            UUID orgId = UUID.randomUUID();
            Organisation unverifiedOrg = createOrganisation(orgId, "Unverified Org", OrganisationType.PROVIDER, status);
            UUID donationId = UUID.randomUUID();
            FoodDonation draftDonation = createDonationEntity(
                    donationId,
                    unverifiedOrg,
                    DonationStatus.DRAFT,
                    true,
                    FIXED_NOW.plusHours(4)
            );

            authenticateAs(orgId, UserRole.ORGANIZATION_ADMIN, status);
            when(organisationRepository.findById(orgId)).thenReturn(Optional.of(unverifiedOrg));
            when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(draftDonation));

            assertThrows(
                    AccessDeniedException.class,
                    () -> foodDonationService.publishDonation(donationId),
                    "Expected AccessDeniedException for status " + status
            );
        }
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject publishing donation without food safety confirmation")
    void shouldRejectPublishingWithoutFoodSafetyConfirmation() {
        UUID donationId = UUID.randomUUID();
        FoodDonation unsafeDraft = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.DRAFT,
                false,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(unsafeDraft));

        InvalidDonationOperationException ex = assertThrows(
                InvalidDonationOperationException.class,
                () -> foodDonationService.publishDonation(donationId)
        );
        assertTrue(ex.getMessage().contains("food safety"));
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject publishing an expired donation")
    void shouldRejectPublishingExpiredDonation() {
        UUID donationId = UUID.randomUUID();
        FoodDonation expiredDraft = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.DRAFT,
                true,
                FIXED_NOW.minusMinutes(5)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(expiredDraft));

        InvalidDonationOperationException ex = assertThrows(
                InvalidDonationOperationException.class,
                () -> foodDonationService.publishDonation(donationId)
        );
        assertTrue(ex.getMessage().contains("expired"));
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject publishing a non-DRAFT donation")
    void shouldRejectPublishingNonDraftDonation() {
        UUID donationId = UUID.randomUUID();
        FoodDonation cancelledDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.CANCELLED,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(cancelledDonation));

        assertThrows(
                InvalidDonationOperationException.class,
                () -> foodDonationService.publishDonation(donationId)
        );
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should cancel DRAFT or AVAILABLE donation successfully")
    void shouldCancelDonationSuccessfully() {
        UUID donationId = UUID.randomUUID();
        FoodDonation availableDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.AVAILABLE,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(availableDonation));
        when(pickupRepository.existsByDonationRequestFoodDonationIdAndStatusIn(
                donationId, PickupStatus.getBlockingStatuses()
        )).thenReturn(false);
        when(foodDonationRepository.save(any(FoodDonation.class))).thenAnswer(inv -> inv.getArgument(0));

        FoodDonationResponse response = foodDonationService.cancelDonation(donationId);

        assertEquals(DonationStatus.CANCELLED, response.getStatus());
        verify(foodDonationRepository).findByIdForUpdate(donationId);
        verify(foodDonationRepository).save(availableDonation);
    }

    @Test
    @DisplayName("Should reject invalid cancellation from terminal status")
    void shouldRejectInvalidCancellationFromTerminalStatus() {
        UUID donationId = UUID.randomUUID();
        FoodDonation completedDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.COMPLETED,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(completedDonation));
        when(pickupRepository.existsByDonationRequestFoodDonationIdAndStatusIn(
                donationId, PickupStatus.getBlockingStatuses()
        )).thenReturn(false);

        assertThrows(
                InvalidDonationOperationException.class,
                () -> foodDonationService.cancelDonation(donationId)
        );
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject cancelling an expired AVAILABLE donation")
    void shouldRejectCancellingExpiredAvailableDonation() {
        UUID donationId = UUID.randomUUID();
        FoodDonation expiredAvailable = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.AVAILABLE,
                true,
                FIXED_NOW.minusMinutes(1)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(expiredAvailable));
        when(pickupRepository.existsByDonationRequestFoodDonationIdAndStatusIn(
                donationId, PickupStatus.getBlockingStatuses()
        )).thenReturn(false);

        InvalidDonationOperationException ex = assertThrows(
                InvalidDonationOperationException.class,
                () -> foodDonationService.cancelDonation(donationId)
        );
        assertTrue(ex.getMessage().contains("expired"));
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject cancelling an expired FULLY_RESERVED donation")
    void shouldRejectCancellingExpiredFullyReservedDonation() {
        UUID donationId = UUID.randomUUID();
        FoodDonation expiredReserved = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.FULLY_RESERVED,
                true,
                FIXED_NOW.minusSeconds(1)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(expiredReserved));
        when(pickupRepository.existsByDonationRequestFoodDonationIdAndStatusIn(
                donationId, PickupStatus.getBlockingStatuses()
        )).thenReturn(false);

        InvalidDonationOperationException ex = assertThrows(
                InvalidDonationOperationException.class,
                () -> foodDonationService.cancelDonation(donationId)
        );
        assertTrue(ex.getMessage().contains("expired"));
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should allow cancelling AVAILABLE, FULLY_RESERVED, and DRAFT donations before deadline")
    void shouldCancelActiveAndDraftDonationsBeforeDeadline() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.save(any(FoodDonation.class))).thenAnswer(inv -> inv.getArgument(0));

        for (DonationStatus initialStatus : List.of(
                DonationStatus.DRAFT,
                DonationStatus.AVAILABLE,
                DonationStatus.FULLY_RESERVED
        )) {
            UUID donationId = UUID.randomUUID();
            FoodDonation donation = createDonationEntity(
                    donationId,
                    verifiedProviderOrg,
                    initialStatus,
                    true,
                    FIXED_NOW.plusHours(2)
            );
            when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
            when(pickupRepository.existsByDonationRequestFoodDonationIdAndStatusIn(
                    donationId, PickupStatus.getBlockingStatuses()
            )).thenReturn(false);

            FoodDonationResponse response = foodDonationService.cancelDonation(donationId);
            assertEquals(DonationStatus.CANCELLED, response.getStatus());
        }
    }

    @Test
    @DisplayName("Should reject cancelling donation with PickupConflictException when blocking pickup exists")
    void shouldRejectCancellingDonationWithBlockingPickup() {
        UUID donationId = UUID.randomUUID();
        FoodDonation reservedDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.FULLY_RESERVED,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(reservedDonation));
        when(pickupRepository.existsByDonationRequestFoodDonationIdAndStatusIn(
                donationId, PickupStatus.getBlockingStatuses()
        )).thenReturn(true);

        assertThrows(
                PickupConflictException.class,
                () -> foodDonationService.cancelDonation(donationId)
        );
        verify(foodDonationRepository).findByIdForUpdate(donationId);
        verify(pickupRepository).existsByDonationRequestFoodDonationIdAndStatusIn(
                donationId, PickupStatus.getBlockingStatuses()
        );
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should propagate ObjectOptimisticLockingFailureException without silently retrying")
    void shouldPropagateOptimisticLockingFailureWithoutRetry() {
        UUID donationId = UUID.randomUUID();
        FoodDonation draftDonation = createDonationEntity(
                donationId,
                verifiedProviderOrg,
                DonationStatus.DRAFT,
                true,
                FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationId)).thenReturn(Optional.of(draftDonation));
        when(foodDonationRepository.save(any(FoodDonation.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(FoodDonation.class, donationId));

        UpdateFoodDonationRequest updateReq = new UpdateFoodDonationRequest(
                "Updated Title", "Updated", FoodCategory.BAKERY,
                new BigDecimal("10.00"), QuantityUnit.KG,
                FIXED_NOW.minusHours(1), FIXED_NOW.plusHours(5),
                "Dry", "None", true, "123 St"
        );

        assertThrows(
                ObjectOptimisticLockingFailureException.class,
                () -> foodDonationService.updateDonation(donationId, updateReq)
        );
        verify(foodDonationRepository, times(1)).save(any(FoodDonation.class));
    }

    @Test
    @DisplayName("Should explicitly reject PLATFORM_ADMIN even if anomalously linked to a PROVIDER organisation")
    void shouldRejectPlatformAdminEvenWithAnomalousOrganisation() {
        authenticateAs(providerOrgId, UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);

        assertThrows(AccessDeniedException.class, () -> foodDonationService.createDonation(validCreateRequest(true)));
        assertThrows(AccessDeniedException.class, () -> foodDonationService.getMyDonations());
        assertThrows(AccessDeniedException.class, () -> foodDonationService.getDonationById(UUID.randomUUID()));
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject LOCKED and INACTIVE users in service layer defense-in-depth")
    void shouldRejectLockedAndInactiveUsers() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED, OrganisationVerificationStatus.VERIFIED);
        assertThrows(LockedException.class, () -> foodDonationService.getMyDonations());

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE, OrganisationVerificationStatus.VERIFIED);
        assertThrows(DisabledException.class, () -> foodDonationService.getMyDonations());
    }

    @Test
    @DisplayName("Should throw InvalidDonationOperationException on null create or update request")
    void shouldRejectNullRequestsGracefully() {
        assertThrows(InvalidDonationOperationException.class, () -> foodDonationService.createDonation(null));
        assertThrows(InvalidDonationOperationException.class, () -> foodDonationService.updateDonation(UUID.randomUUID(), null));
        verify(foodDonationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should enforce deterministic Clock-based time validation on create and update")
    void shouldEnforceTimeValidationOnCreateAndUpdate() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        // 1. Reject availableUntil in the past / not in future
        CreateFoodDonationRequest pastDeadline = new CreateFoodDonationRequest(
                "Past Deadline", "Desc", FoodCategory.BAKERY, new BigDecimal("5.00"), QuantityUnit.KG,
                FIXED_NOW.minusHours(3), FIXED_NOW.minusMinutes(1),
                "Dry", "None", true, "123 St"
        );
        assertThrows(InvalidDonationOperationException.class, () -> foodDonationService.createDonation(pastDeadline));

        // 2. Reject preparedAt unreasonably far in the future (> 7 days)
        CreateFoodDonationRequest farFuturePrepared = new CreateFoodDonationRequest(
                "Far Future", "Desc", FoodCategory.BAKERY, new BigDecimal("5.00"), QuantityUnit.KG,
                FIXED_NOW.plusDays(8), FIXED_NOW.plusDays(9),
                "Dry", "None", true, "123 St"
        );
        assertThrows(InvalidDonationOperationException.class, () -> foodDonationService.createDonation(farFuturePrepared));

        // 3. Reject availableUntil <= preparedAt
        CreateFoodDonationRequest invertedWindow = new CreateFoodDonationRequest(
                "Inverted", "Desc", FoodCategory.BAKERY, new BigDecimal("5.00"), QuantityUnit.KG,
                FIXED_NOW.plusHours(4), FIXED_NOW.plusHours(3),
                "Dry", "None", true, "123 St"
        );
        assertThrows(InvalidDonationOperationException.class, () -> foodDonationService.createDonation(invertedWindow));

        // 4. Permit legitimate advance draft within tolerance (e.g., 2 days in advance)
        CreateFoodDonationRequest validAdvanceDraft = new CreateFoodDonationRequest(
                "Planned Catering Event", "Desc", FoodCategory.COOKED_MEALS, new BigDecimal("20.00"), QuantityUnit.KG,
                FIXED_NOW.plusDays(2), FIXED_NOW.plusDays(2).plusHours(5),
                "Keep refrigerated", "None", true, "123 St"
        );
        when(foodDonationRepository.save(any(FoodDonation.class))).thenAnswer(inv -> {
            FoodDonation saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        FoodDonationResponse createdAdvance = foodDonationService.createDonation(validAdvanceDraft);
        assertEquals(DonationStatus.DRAFT, createdAdvance.getStatus());

        // 5. Reject past deadline on updateDonation as well
        UUID draftId = createdAdvance.getId();
        FoodDonation existingDraft = createDonationEntity(
                draftId, verifiedProviderOrg, DonationStatus.DRAFT, true, FIXED_NOW.plusHours(4)
        );
        when(foodDonationRepository.findById(draftId)).thenReturn(Optional.of(existingDraft));

        UpdateFoodDonationRequest pastUpdate = new UpdateFoodDonationRequest(
                "Title", "Desc", FoodCategory.BAKERY, new BigDecimal("5.00"), QuantityUnit.KG,
                FIXED_NOW.minusHours(2), FIXED_NOW,
                "Dry", "None", true, "123 St"
        );
        assertThrows(InvalidDonationOperationException.class, () -> foodDonationService.updateDonation(draftId, pastUpdate));
    }

    @Test
    @DisplayName("Should compute remainingQuantity for provider getDonationById and batch getMyDonations without N+1")
    void shouldComputeRemainingQuantityForProviderViews() {
        UUID donationAId = UUID.randomUUID();
        UUID donationBId = UUID.randomUUID();
        FoodDonation donationA = createDonationEntity(
                donationAId, verifiedProviderOrg, DonationStatus.AVAILABLE, true, FIXED_NOW.plusHours(4)
        );
        FoodDonation donationB = createDonationEntity(
                donationBId, verifiedProviderOrg, DonationStatus.FULLY_RESERVED, true, FIXED_NOW.plusHours(4)
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findById(donationAId)).thenReturn(Optional.of(donationA));
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationAId)).thenReturn(new BigDecimal("4.00"));

        FoodDonationResponse single = foodDonationService.getDonationById(donationAId);
        assertEquals(new BigDecimal("15.50"), single.getQuantity());
        assertEquals(new BigDecimal("11.50"), single.getRemainingQuantity());

        when(foodDonationRepository.findByProviderOrganisationId(providerOrgId)).thenReturn(List.of(donationA, donationB));
        DonationRequestRepository.DonationApprovedQuantityProjection projA =
                mock(DonationRequestRepository.DonationApprovedQuantityProjection.class);
        when(projA.getFoodDonationId()).thenReturn(donationAId);
        when(projA.getApprovedQuantity()).thenReturn(new BigDecimal("4.00"));
        DonationRequestRepository.DonationApprovedQuantityProjection projB =
                mock(DonationRequestRepository.DonationApprovedQuantityProjection.class);
        when(projB.getFoodDonationId()).thenReturn(donationBId);
        when(projB.getApprovedQuantity()).thenReturn(new BigDecimal("15.50"));
        when(donationRequestRepository.sumApprovedQuantitiesByDonationIds(List.of(donationAId, donationBId)))
                .thenReturn(List.of(projA, projB));

        List<FoodDonationResponse> list = foodDonationService.getMyDonations();
        assertEquals(2, list.size());
        assertEquals(new BigDecimal("11.50"), list.get(0).getRemainingQuantity());
        assertEquals(new BigDecimal("0.00"), list.get(1).getRemainingQuantity());
        verify(donationRequestRepository).sumApprovedQuantitiesByDonationIds(List.of(donationAId, donationBId));
    }

    @Test
    @DisplayName("Should lock and cancel PENDING and APPROVED requests and notify deduplicated NGOs on donation cancellation")
    void shouldCancelOpenRequestsAndNotifyNgosOnDonationCancellation() {
        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonationEntity(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, true, FIXED_NOW.plusHours(4)
        );
        Organisation ngoA = createOrganisation(UUID.randomUUID(), "NGO A", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED);
        Organisation ngoB = createOrganisation(UUID.randomUUID(), "NGO B", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED);

        DonationRequest pendingReq = new DonationRequest(
                donation, ngoA, new BigDecimal("3.00"), QuantityUnit.KG, DonationRequestStatus.PENDING, null, null
        );
        DonationRequest approvedReq = new DonationRequest(
                donation, ngoB, new BigDecimal("5.00"), QuantityUnit.KG, DonationRequestStatus.APPROVED, null, null
        );

        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(pickupRepository.existsByDonationRequestFoodDonationIdAndStatusIn(donationId, PickupStatus.getBlockingStatuses()))
                .thenReturn(false);
        when(donationRequestRepository.findByFoodDonationIdAndStatusInForUpdate(eq(donationId), anyCollection()))
                .thenReturn(List.of(pendingReq, approvedReq));
        when(foodDonationRepository.save(donation)).thenReturn(donation);

        FoodDonationResponse res = foodDonationService.cancelDonation(donationId);

        assertEquals(DonationStatus.CANCELLED, res.getStatus());
        assertEquals(DonationRequestStatus.CANCELLED, pendingReq.getStatus());
        assertEquals(DonationRequestStatus.CANCELLED, approvedReq.getStatus());
        verify(donationRequestRepository).saveAllAndFlush(List.of(pendingReq, approvedReq));
        verify(notificationService).notifyDonationCancelled(eq(donation), argThat(ids ->
                ids.size() == 2 && ids.contains(ngoA.getId()) && ids.contains(ngoB.getId())));
    }
}
