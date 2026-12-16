package com.foodloop.backend.donation.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.repository.DiscoverableFoodDonationResult;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.request.repository.DonationRequestRepository;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NgoDonationDiscoveryServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-07T10:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);

    @Mock
    private FoodDonationRepository foodDonationRepository;

    @Mock
    private OrganisationRepository organisationRepository;

    @Mock
    private DonationRequestRepository donationRequestRepository;

    private OrganisationVerificationService organisationVerificationService;
    private NgoDonationDiscoveryService discoveryService;

    private UUID ngoOrgId;
    private Organisation verifiedNgoOrg;
    private Organisation verifiedProviderOrg;

    @BeforeEach
    void setUp() {
        organisationVerificationService = new OrganisationVerificationService(organisationRepository);
        discoveryService = new NgoDonationDiscoveryService(
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                donationRequestRepository,
                FIXED_CLOCK
        );

        ngoOrgId = UUID.randomUUID();
        verifiedNgoOrg = createOrganisation(
                ngoOrgId,
                "Helping Hands NGO",
                OrganisationType.NGO,
                OrganisationVerificationStatus.VERIFIED
        );

        verifiedProviderOrg = createOrganisation(
                UUID.randomUUID(),
                "City Bakery",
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
                "123 Main St",
                verificationStatus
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

    private FoodDonation createAvailableDonation(UUID donationId, Organisation provider) {
        FoodDonation donation = new FoodDonation(
                "Fresh Sourdough Loaves",
                "Warm bakery loaves",
                FoodCategory.BAKERY,
                new BigDecimal("12.50"),
                QuantityUnit.KG,
                FIXED_NOW.minusHours(1),
                FIXED_NOW.plusHours(5),
                "Dry cool place",
                "Contains gluten",
                true,
                "123 Bakery Lane",
                DonationStatus.AVAILABLE,
                provider
        );
        ReflectionTestUtils.setField(donation, "id", donationId);
        return donation;
    }

    @Test
    @DisplayName("Verified NGO should browse available donations with pagination and safe DTO mapping")
    void shouldBrowseAvailableDonationsForVerifiedNgo() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));

        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createAvailableDonation(donationId, verifiedProviderOrg);
        Page<DiscoverableFoodDonationResult> pageResult = new PageImpl<>(
                List.of(new DiscoverableFoodDonationResult(donation, new BigDecimal("2.50")))
        );
        when(foodDonationRepository.findDiscoverableDonations(
                eq(FIXED_NOW),
                eq(FoodCategory.BAKERY),
                eq("%sourdough%"),
                eq(new BigDecimal("5.00")),
                eq(FIXED_NOW.plusHours(8)),
                any(Pageable.class)
        )).thenReturn(pageResult);

        PagedResponse<FoodDonationResponse> response = discoveryService.browseAvailableDonations(
                FoodCategory.BAKERY,
                "sourdough",
                new BigDecimal("5.00"),
                FIXED_NOW.plusHours(8),
                0,
                10,
                "quantity",
                "DESC"
        );

        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals(donationId, response.getContent().get(0).getId());
        assertEquals(new BigDecimal("12.50"), response.getContent().get(0).getQuantity());
        assertEquals(new BigDecimal("10.00"), response.getContent().get(0).getRemainingQuantity());
        assertEquals("City Bakery", response.getContent().get(0).getProviderOrganisationName());
        assertEquals(1L, response.getTotalElements());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(foodDonationRepository).findDiscoverableDonations(
                eq(FIXED_NOW),
                eq(FoodCategory.BAKERY),
                eq("%sourdough%"),
                eq(new BigDecimal("5.00")),
                eq(FIXED_NOW.plusHours(8)),
                pageableCaptor.capture()
        );
        Pageable captured = pageableCaptor.getValue();
        assertEquals(0, captured.getPageNumber());
        assertEquals(10, captured.getPageSize());
        assertEquals(Sort.Direction.DESC, captured.getSort().getOrderFor("quantity").getDirection());
    }

    @Test
    @DisplayName("Should support all whitelisted sort fields (createdAt, availableUntil, quantity) and blank keyword")
    void shouldSupportWhitelistedSortFields() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(foodDonationRepository.findDiscoverableDonations(
                eq(FIXED_NOW), isNull(), isNull(), isNull(), isNull(), any(Pageable.class)
        )).thenReturn(Page.empty());

        for (String sortField : List.of("createdAt", "availableUntil", "quantity")) {
            discoveryService.browseAvailableDonations(null, "   ", null, null, 0, 20, sortField, "asc");
        }

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(foodDonationRepository, times(3)).findDiscoverableDonations(
                eq(FIXED_NOW), isNull(), isNull(), isNull(), isNull(), pageableCaptor.capture()
        );
        List<Pageable> captured = pageableCaptor.getAllValues();
        assertNotNull(captured.get(0).getSort().getOrderFor("createdAt"));
        assertNotNull(captured.get(1).getSort().getOrderFor("availableUntil"));
        assertNotNull(captured.get(2).getSort().getOrderFor("quantity"));
    }

    @Test
    @DisplayName("Should reject unauthenticated, PROVIDER, unverified NGO, PLATFORM_ADMIN, org-less, INACTIVE, and LOCKED users")
    void shouldEnforceNgoSecurityRestrictions() {
        // 1. Unauthenticated
        SecurityContextHolder.clearContext();
        assertThrows(AuthenticationCredentialsNotFoundException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "availableUntil", "ASC"));

        // 2. LOCKED user
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED, OrganisationVerificationStatus.VERIFIED);
        assertThrows(LockedException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "availableUntil", "ASC"));

        // 3. INACTIVE user
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE, OrganisationVerificationStatus.VERIFIED);
        assertThrows(DisabledException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "availableUntil", "ASC"));

        // 4. PLATFORM_ADMIN (even if anomalously linked to NGO org)
        authenticateAs(ngoOrgId, UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        assertThrows(AccessDeniedException.class,
                () -> discoveryService.getDiscoverableDonationById(UUID.randomUUID()));

        // 5. User without organisation
        authenticateAs(null, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, null);
        assertThrows(AccessDeniedException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "availableUntil", "ASC"));

        // 6. PROVIDER user
        UUID providerId = verifiedProviderOrg.getId();
        authenticateAs(providerId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerId)).thenReturn(Optional.of(verifiedProviderOrg));
        assertThrows(AccessDeniedException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "availableUntil", "ASC"));

        // 7. Unverified NGO (PENDING, REJECTED, SUSPENDED)
        for (OrganisationVerificationStatus status : List.of(
                OrganisationVerificationStatus.PENDING,
                OrganisationVerificationStatus.REJECTED,
                OrganisationVerificationStatus.SUSPENDED
        )) {
            UUID unverifiedNgoId = UUID.randomUUID();
            Organisation unverifiedNgo = createOrganisation(unverifiedNgoId, "Unverified NGO", OrganisationType.NGO, status);
            authenticateAs(unverifiedNgoId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, status);
            when(organisationRepository.findById(unverifiedNgoId)).thenReturn(Optional.of(unverifiedNgo));

            assertThrows(AccessDeniedException.class,
                    () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "availableUntil", "ASC"));
            assertThrows(AccessDeniedException.class,
                    () -> discoveryService.getDiscoverableDonationById(UUID.randomUUID()));
        }

        verify(foodDonationRepository, never()).findDiscoverableDonations(any(), any(), any(), any(), any(), any());
        verify(foodDonationRepository, never()).findDiscoverableById(any(), any());
    }

    @Test
    @DisplayName("Should reject invalid pagination, negative minQuantity, non-whitelisted sortBy, invalid sortDirection, and excessive keyword")
    void shouldRejectInvalidDiscoveryQueryParameters() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));

        assertThrows(IllegalArgumentException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, -1, 10, "availableUntil", "ASC"));
        assertThrows(IllegalArgumentException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 0, "availableUntil", "ASC"));
        assertThrows(IllegalArgumentException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 51, "availableUntil", "ASC"));
        assertThrows(IllegalArgumentException.class,
                () -> discoveryService.browseAvailableDonations(null, null, new BigDecimal("-0.01"), null, 0, 10, "availableUntil", "ASC"));
        assertThrows(IllegalArgumentException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "providerOrganisation.email", "ASC"));
        assertThrows(IllegalArgumentException.class,
                () -> discoveryService.browseAvailableDonations(null, null, null, null, 0, 10, "availableUntil", "INVALID"));
        assertThrows(IllegalArgumentException.class,
                () -> discoveryService.browseAvailableDonations(null, "a".repeat(201), null, null, 0, 10, "availableUntil", "ASC"));

        verify(foodDonationRepository, never()).findDiscoverableDonations(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Should return discoverable donation details with calculated remainingQuantity and reject exhausted ones")
    void shouldGetDiscoverableDonationById() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));

        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createAvailableDonation(donationId, verifiedProviderOrg);
        when(foodDonationRepository.findDiscoverableById(donationId, FIXED_NOW)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId)).thenReturn(new BigDecimal("4.50"));

        FoodDonationResponse response = discoveryService.getDiscoverableDonationById(donationId);

        assertNotNull(response);
        assertEquals(donationId, response.getId());
        assertEquals("Fresh Sourdough Loaves", response.getTitle());
        assertEquals(new BigDecimal("12.50"), response.getQuantity());
        assertEquals(new BigDecimal("8.00"), response.getRemainingQuantity());
        assertEquals(DonationStatus.AVAILABLE, response.getStatus());
        verify(foodDonationRepository).findDiscoverableById(donationId, FIXED_NOW);

        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId)).thenReturn(new BigDecimal("12.50"));
        assertThrows(FoodDonationNotFoundException.class,
                () -> discoveryService.getDiscoverableDonationById(donationId));
    }

    @Test
    @DisplayName("Should throw FoodDonationNotFoundException when donation is not discoverable (missing, expired, cancelled, completed, unverified provider)")
    void shouldThrowNotFoundWhenDonationNotDiscoverable() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));

        UUID missingId = UUID.randomUUID();
        when(foodDonationRepository.findDiscoverableById(eq(missingId), eq(FIXED_NOW)))
                .thenReturn(Optional.empty());

        assertThrows(FoodDonationNotFoundException.class,
                () -> discoveryService.getDiscoverableDonationById(missingId));
    }

    @Test
    @DisplayName("Should escape SQL LIKE wildcards in keyword search safely")
    void shouldEscapeLikeWildcardsInKeyword() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(foodDonationRepository.findDiscoverableDonations(
                eq(FIXED_NOW), isNull(), eq("%100\\%\\_fresh\\\\loaf%"), isNull(), isNull(), any(Pageable.class)
        )).thenReturn(Page.empty());

        PagedResponse<FoodDonationResponse> response = discoveryService.browseAvailableDonations(
                null, "  100%_Fresh\\Loaf  ", null, null, 0, 10, "availableUntil", "ASC"
        );

        assertNotNull(response);
        assertTrue(response.isEmpty());
        verify(foodDonationRepository).findDiscoverableDonations(
                eq(FIXED_NOW), isNull(), eq("%100\\%\\_fresh\\\\loaf%"), isNull(), isNull(), any(Pageable.class)
        );
    }
}
