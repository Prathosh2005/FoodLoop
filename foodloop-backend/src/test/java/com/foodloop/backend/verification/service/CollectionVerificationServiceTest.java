package com.foodloop.backend.verification.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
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
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.exception.PickupNotFoundException;
import com.foodloop.backend.pickup.repository.PickupReferenceIds;
import com.foodloop.backend.pickup.repository.PickupRepository;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.repository.DonationRequestRepository;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import com.foodloop.backend.verification.dto.CollectionVerificationResponse;
import com.foodloop.backend.verification.dto.GenerateVerificationTokenResponse;
import com.foodloop.backend.verification.dto.VerifyCollectionRequest;
import com.foodloop.backend.verification.entity.CollectionVerification;
import com.foodloop.backend.verification.entity.PickupVerificationToken;
import com.foodloop.backend.verification.entity.PickupVerificationTokenStatus;
import com.foodloop.backend.verification.repository.CollectionVerificationRepository;
import com.foodloop.backend.verification.repository.PickupVerificationTokenReference;
import com.foodloop.backend.verification.repository.PickupVerificationTokenRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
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
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CollectionVerificationServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-09T10:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);
    private static final long EXPIRATION_MINUTES = 30L;

    @Mock
    private PickupVerificationTokenRepository tokenRepository;
    @Mock
    private CollectionVerificationRepository collectionVerificationRepository;
    @Mock
    private PickupRepository pickupRepository;
    @Mock
    private DonationRequestRepository donationRequestRepository;
    @Mock
    private FoodDonationRepository foodDonationRepository;
    @Mock
    private OrganisationRepository organisationRepository;
    @Mock
    private UserRepository userRepository;

    private OrganisationVerificationService organisationVerificationService;
    private CollectionVerificationService verificationService;

    private Organisation verifiedProvider;
    private Organisation verifiedNgo;
    private User providerUser;
    private User ngoUser;

    @BeforeEach
    void setUp() {
        organisationVerificationService = new OrganisationVerificationService(organisationRepository);
        verificationService = new CollectionVerificationService(
                tokenRepository,
                collectionVerificationRepository,
                pickupRepository,
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                userRepository,
                organisationVerificationService,
                FIXED_CLOCK,
                EXPIRATION_MINUTES
        );

        verifiedProvider = createOrg("City Bakery", OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED);
        verifiedNgo = createOrg("Helping Hands NGO", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED);
        providerUser = createUser(verifiedProvider, "prov@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        ngoUser = createUser(verifiedNgo, "ngo@hands.org", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Organisation createOrg(String name, OrganisationType type, OrganisationVerificationStatus status) {
        UUID id = UUID.randomUUID();
        Organisation org = new Organisation(
                name, type, "Desc", name.toLowerCase().replace(" ", "") + "@ex.com",
                "1234567890", "REG-" + id.toString().substring(0, 8), "123 St", status
        );
        ReflectionTestUtils.setField(org, "id", id);
        return org;
    }

    private User createUser(Organisation org, String email, UserRole role, UserStatus status) {
        User user = new User("Test", "User", email, "hash", "1234567890", role, status, org);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    private void authenticateAs(User user) {
        CustomUserDetails details = CustomUserDetails.fromUser(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    private FoodDonation createDonation(Organisation provider, DonationStatus status) {
        FoodDonation donation = new FoodDonation(
                "Fresh Bread", "Loaves", FoodCategory.BAKERY, new BigDecimal("20.00"), QuantityUnit.KG,
                FIXED_NOW.minusHours(1), FIXED_NOW.plusHours(6), "Dry", "Gluten", true, "123 St", status, provider
        );
        ReflectionTestUtils.setField(donation, "id", UUID.randomUUID());
        return donation;
    }

    private DonationRequest createRequest(FoodDonation donation, Organisation ngo, DonationRequestStatus status) {
        DonationRequest req = new DonationRequest(
                donation, ngo, new BigDecimal("10.00"), QuantityUnit.KG, status, "For kitchen", null
        );
        ReflectionTestUtils.setField(req, "id", UUID.randomUUID());
        return req;
    }

    private Pickup createPickup(DonationRequest request, PickupStatus status) {
        Pickup pickup = new Pickup(request, FIXED_NOW.plusHours(1), "123 St", null);
        if (status == PickupStatus.CONFIRMED) {
            pickup.transitionStatus(PickupStatus.CONFIRMED);
        } else if (status == PickupStatus.IN_PROGRESS) {
            pickup.transitionStatus(PickupStatus.CONFIRMED);
            pickup.transitionStatus(PickupStatus.IN_PROGRESS);
        } else if (status == PickupStatus.CANCELLED || status == PickupStatus.FAILED) {
            pickup.transitionStatus(status);
        } else if (status != PickupStatus.SCHEDULED) {
            throw new IllegalArgumentException("Unsupported test initial status: " + status);
        }
        ReflectionTestUtils.setField(pickup, "id", UUID.randomUUID());
        return pickup;
    }

    private PickupReferenceIds refIds(UUID requestId, UUID donationId) {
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

    private PickupVerificationTokenReference tokenRef(UUID tokenId, UUID pickupId, UUID requestId, UUID donationId) {
        return new PickupVerificationTokenReference() {
            @Override
            public UUID getTokenId() {
                return tokenId;
            }

            @Override
            public UUID getPickupId() {
                return pickupId;
            }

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

    @Test
    @DisplayName("Provider generates 256-bit random QR token, stores only SHA-256 hash, masks toString, and replaces prior active tokens")
    void generateVerificationTokenStoresHashAndReplacesPreviousActiveToken() {
        FoodDonation donation = createDonation(verifiedProvider, DonationStatus.FULLY_RESERVED);
        DonationRequest request = createRequest(donation, verifiedNgo, DonationRequestStatus.APPROVED);
        Pickup pickup = createPickup(request, PickupStatus.IN_PROGRESS);

        PickupVerificationToken priorToken = new PickupVerificationToken(
                pickup, providerUser, "a".repeat(64), FIXED_NOW.plusMinutes(15)
        );
        ReflectionTestUtils.setField(priorToken, "id", UUID.randomUUID());

        authenticateAs(providerUser);
        when(organisationRepository.findById(verifiedProvider.getId())).thenReturn(Optional.of(verifiedProvider));
        when(organisationRepository.findById(verifiedNgo.getId())).thenReturn(Optional.of(verifiedNgo));
        when(userRepository.findById(providerUser.getId())).thenReturn(Optional.of(providerUser));
        when(pickupRepository.findReferenceIdsById(pickup.getId())).thenReturn(Optional.of(refIds(request.getId(), donation.getId())));
        when(foodDonationRepository.findByIdForUpdate(donation.getId())).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(pickup.getId())).thenReturn(Optional.of(pickup));
        when(collectionVerificationRepository.existsByPickupId(pickup.getId())).thenReturn(false);
        when(tokenRepository.findActiveByPickupIdForUpdate(pickup.getId())).thenReturn(List.of(priorToken));
        when(tokenRepository.saveAndFlush(any(PickupVerificationToken.class))).thenAnswer(inv -> inv.getArgument(0));

        GenerateVerificationTokenResponse response = verificationService.generateVerificationToken(pickup.getId());

        assertNotNull(response.getVerificationToken());
        byte[] decodedEntropy = Base64.getUrlDecoder().decode(response.getVerificationToken());
        assertEquals(32, decodedEntropy.length, "Token must carry 256 bits of random entropy");
        assertEquals(FIXED_NOW.plusMinutes(EXPIRATION_MINUTES), response.getExpiresAt());
        assertEquals(PickupStatus.IN_PROGRESS, response.getPickupStatus());
        assertFalse(response.toString().contains(response.getVerificationToken()));

        assertEquals(PickupVerificationTokenStatus.REPLACED, priorToken.getStatus());
        assertEquals(FIXED_NOW, priorToken.getReplacedAt());

        ArgumentCaptor<PickupVerificationToken> savedCaptor = ArgumentCaptor.forClass(PickupVerificationToken.class);
        verify(tokenRepository).saveAndFlush(savedCaptor.capture());
        PickupVerificationToken persisted = savedCaptor.getValue();
        assertNotEquals(response.getVerificationToken(), persisted.getTokenHash());
        assertEquals(CollectionVerificationService.sha256Hex(response.getVerificationToken()), persisted.getTokenHash());
        assertEquals(64, persisted.getTokenHash().length());

        InOrder order = inOrder(pickupRepository, foodDonationRepository, donationRequestRepository, tokenRepository);
        order.verify(pickupRepository).findReferenceIdsById(pickup.getId());
        order.verify(foodDonationRepository).findByIdForUpdate(donation.getId());
        order.verify(donationRequestRepository).findByIdForUpdate(request.getId());
        order.verify(pickupRepository).findByIdForUpdate(pickup.getId());
        order.verify(tokenRepository).findActiveByPickupIdForUpdate(pickup.getId());
    }

    @Test
    @DisplayName("Valid NGO verification consumes token, completes pickup with Clock timestamp, creates single verification, and preserves donation quantities")
    void verifyCollectionCompletesPickupAtomicallyAndPreservesDonationQuantities() {
        FoodDonation donation = createDonation(verifiedProvider, DonationStatus.FULLY_RESERVED);
        DonationRequest request = createRequest(donation, verifiedNgo, DonationRequestStatus.APPROVED);
        Pickup pickup = createPickup(request, PickupStatus.IN_PROGRESS);
        String rawToken = CollectionVerificationService.generateRawToken();
        String hash = CollectionVerificationService.sha256Hex(rawToken);
        PickupVerificationToken activeToken = new PickupVerificationToken(
                pickup, providerUser, hash, FIXED_NOW.plusMinutes(10)
        );
        ReflectionTestUtils.setField(activeToken, "id", UUID.randomUUID());

        authenticateAs(ngoUser);
        when(organisationRepository.findById(verifiedNgo.getId())).thenReturn(Optional.of(verifiedNgo));
        when(organisationRepository.findById(verifiedProvider.getId())).thenReturn(Optional.of(verifiedProvider));
        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(ngoUser));
        when(tokenRepository.findReferenceByTokenHash(hash)).thenReturn(
                Optional.of(tokenRef(activeToken.getId(), pickup.getId(), request.getId(), donation.getId()))
        );
        when(foodDonationRepository.findByIdForUpdate(donation.getId())).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(pickup.getId())).thenReturn(Optional.of(pickup));
        when(tokenRepository.findByIdForUpdate(activeToken.getId())).thenReturn(Optional.of(activeToken));
        when(collectionVerificationRepository.existsByPickupId(pickup.getId())).thenReturn(false);
        when(tokenRepository.saveAndFlush(any(PickupVerificationToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pickupRepository.saveAndFlush(any(Pickup.class))).thenAnswer(inv -> inv.getArgument(0));
        when(collectionVerificationRepository.saveAndFlush(any(CollectionVerification.class))).thenAnswer(inv -> {
            CollectionVerification cv = inv.getArgument(0);
            ReflectionTestUtils.setField(cv, "id", UUID.randomUUID());
            return cv;
        });

        CollectionVerificationResponse response =
                verificationService.verifyCollection(new VerifyCollectionRequest(rawToken));

        assertEquals(PickupStatus.COMPLETED, response.getPickupStatus());
        assertEquals(FIXED_NOW, response.getActualCollectedAt());
        assertEquals(FIXED_NOW, response.getVerifiedAt());
        assertEquals(ngoUser.getId(), response.getVerifiedByUserId());
        assertTrue(response.getTokenConsumed());
        assertEquals(PickupVerificationTokenStatus.CONSUMED, activeToken.getStatus());
        assertEquals(FIXED_NOW, pickup.getActualCollectedAt());

        // Quantity and donation status integrity preserved
        assertEquals(DonationRequestStatus.APPROVED, request.getStatus());
        assertEquals(new BigDecimal("10.00"), request.getRequestedQuantity());
        assertEquals(DonationStatus.FULLY_RESERVED, donation.getStatus());
        assertEquals(new BigDecimal("20.00"), donation.getQuantity());

        InOrder order = inOrder(tokenRepository, foodDonationRepository, donationRequestRepository, pickupRepository);
        order.verify(tokenRepository).findReferenceByTokenHash(hash);
        order.verify(foodDonationRepository).findByIdForUpdate(donation.getId());
        order.verify(donationRequestRepository).findByIdForUpdate(request.getId());
        order.verify(pickupRepository).findByIdForUpdate(pickup.getId());
        order.verify(tokenRepository).findByIdForUpdate(activeToken.getId());
        verify(collectionVerificationRepository, times(1)).saveAndFlush(any(CollectionVerification.class));
    }

    @Test
    @DisplayName("Verification rejects expired, unknown, replaced, consumed, wrong-NGO, and non-IN_PROGRESS cases with identical generic message")
    void verifyCollectionEnforcesExpirySingleUseOwnershipAndGenericErrors() {
        FoodDonation donation = createDonation(verifiedProvider, DonationStatus.AVAILABLE);
        DonationRequest request = createRequest(donation, verifiedNgo, DonationRequestStatus.APPROVED);
        Pickup pickup = createPickup(request, PickupStatus.IN_PROGRESS);
        String rawToken = CollectionVerificationService.generateRawToken();
        String hash = CollectionVerificationService.sha256Hex(rawToken);

        authenticateAs(ngoUser);
        when(organisationRepository.findById(verifiedNgo.getId())).thenReturn(Optional.of(verifiedNgo));
        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(ngoUser));

        // 1. Unknown token
        when(tokenRepository.findReferenceByTokenHash(hash)).thenReturn(Optional.empty());
        InvalidPickupOperationException unknownEx = assertThrows(InvalidPickupOperationException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        assertEquals(CollectionVerificationService.GENERIC_VERIFICATION_ERROR, unknownEx.getMessage());

        // 2. Expired token (at exact expiry boundary using Clock)
        PickupVerificationToken expiredToken = new PickupVerificationToken(
                pickup, providerUser, hash, FIXED_NOW
        );
        ReflectionTestUtils.setField(expiredToken, "id", UUID.randomUUID());
        when(tokenRepository.findReferenceByTokenHash(hash)).thenReturn(
                Optional.of(tokenRef(expiredToken.getId(), pickup.getId(), request.getId(), donation.getId()))
        );
        when(foodDonationRepository.findByIdForUpdate(donation.getId())).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(pickup.getId())).thenReturn(Optional.of(pickup));
        when(tokenRepository.findByIdForUpdate(expiredToken.getId())).thenReturn(Optional.of(expiredToken));

        InvalidPickupOperationException expiredEx = assertThrows(InvalidPickupOperationException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        assertEquals(CollectionVerificationService.GENERIC_VERIFICATION_ERROR, expiredEx.getMessage());

        // 3. Replaced token
        PickupVerificationToken replacedToken = new PickupVerificationToken(
                pickup, providerUser, hash, FIXED_NOW.plusMinutes(20)
        );
        ReflectionTestUtils.setField(replacedToken, "id", expiredToken.getId());
        replacedToken.markReplaced(FIXED_NOW.minusMinutes(1));
        when(tokenRepository.findByIdForUpdate(expiredToken.getId())).thenReturn(Optional.of(replacedToken));
        InvalidPickupOperationException replacedEx = assertThrows(InvalidPickupOperationException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        assertEquals(CollectionVerificationService.GENERIC_VERIFICATION_ERROR, replacedEx.getMessage());

        // 4. Consumed token
        PickupVerificationToken consumedToken = new PickupVerificationToken(
                pickup, providerUser, hash, FIXED_NOW.plusMinutes(20)
        );
        ReflectionTestUtils.setField(consumedToken, "id", expiredToken.getId());
        consumedToken.markConsumed(FIXED_NOW.minusMinutes(1));
        when(tokenRepository.findByIdForUpdate(expiredToken.getId())).thenReturn(Optional.of(consumedToken));
        InvalidPickupOperationException consumedEx = assertThrows(InvalidPickupOperationException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        assertEquals(CollectionVerificationService.GENERIC_VERIFICATION_ERROR, consumedEx.getMessage());

        // 5. Wrong NGO organisation gets exact same generic error (no 403/404 oracle)
        Organisation otherNgo = createOrg("Other NGO", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED);
        User otherNgoUser = createUser(otherNgo, "other@ngo.org", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        PickupVerificationToken activeToken = new PickupVerificationToken(
                pickup, providerUser, hash, FIXED_NOW.plusMinutes(20)
        );
        ReflectionTestUtils.setField(activeToken, "id", expiredToken.getId());
        authenticateAs(otherNgoUser);
        when(organisationRepository.findById(otherNgo.getId())).thenReturn(Optional.of(otherNgo));
        when(userRepository.findById(otherNgoUser.getId())).thenReturn(Optional.of(otherNgoUser));
        when(tokenRepository.findByIdForUpdate(expiredToken.getId())).thenReturn(Optional.of(activeToken));

        InvalidPickupOperationException wrongNgoEx = assertThrows(InvalidPickupOperationException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));
        assertEquals(CollectionVerificationService.GENERIC_VERIFICATION_ERROR, wrongNgoEx.getMessage());

        // 6. Pickup not IN_PROGRESS
        authenticateAs(ngoUser);
        Pickup confirmedPickup = createPickup(request, PickupStatus.CONFIRMED);
        ReflectionTestUtils.setField(confirmedPickup, "id", pickup.getId());
        when(pickupRepository.findByIdForUpdate(pickup.getId())).thenReturn(Optional.of(confirmedPickup));
        assertThrows(InvalidPickupOperationException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest(rawToken)));

        verify(collectionVerificationRepository, never()).saveAndFlush(any());
        assertTrue(CollectionVerificationService.constantTimeHashEquals(hash, hash));
        assertFalse(CollectionVerificationService.constantTimeHashEquals(hash, "0".repeat(64)));
    }

    @Test
    @DisplayName("Rejects cross-org provider QR generation (404), non-IN_PROGRESS QR generation (400), provider verification (403), and unverified orgs (403)")
    void enforcesRoleOrgVerificationAndStatusGuards() {
        FoodDonation donation = createDonation(verifiedProvider, DonationStatus.AVAILABLE);
        DonationRequest request = createRequest(donation, verifiedNgo, DonationRequestStatus.APPROVED);
        Pickup confirmedPickup = createPickup(request, PickupStatus.CONFIRMED);

        // Provider cannot generate QR for CONFIRMED pickup
        authenticateAs(providerUser);
        when(organisationRepository.findById(verifiedProvider.getId())).thenReturn(Optional.of(verifiedProvider));
        when(userRepository.findById(providerUser.getId())).thenReturn(Optional.of(providerUser));
        when(pickupRepository.findReferenceIdsById(confirmedPickup.getId()))
                .thenReturn(Optional.of(refIds(request.getId(), donation.getId())));
        when(foodDonationRepository.findByIdForUpdate(donation.getId())).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        when(pickupRepository.findByIdForUpdate(confirmedPickup.getId())).thenReturn(Optional.of(confirmedPickup));
        assertThrows(InvalidPickupOperationException.class,
                () -> verificationService.generateVerificationToken(confirmedPickup.getId()));

        // Cross-org provider receives 404 PickupNotFoundException
        Organisation otherProvider = createOrg("Other Bakery", OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED);
        User otherProvUser = createUser(otherProvider, "other@bakery.com", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        authenticateAs(otherProvUser);
        when(organisationRepository.findById(otherProvider.getId())).thenReturn(Optional.of(otherProvider));
        when(userRepository.findById(otherProvUser.getId())).thenReturn(Optional.of(otherProvUser));
        assertThrows(PickupNotFoundException.class,
                () -> verificationService.generateVerificationToken(confirmedPickup.getId()));

        // Provider attempting verifyCollection is rejected with 403
        authenticateAs(providerUser);
        assertThrows(AccessDeniedException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest("any-token")));

        // Unverified NGO rejected with 403
        Organisation pendingNgo = createOrg("Pending NGO", OrganisationType.NGO, OrganisationVerificationStatus.PENDING);
        User pendingNgoUser = createUser(pendingNgo, "pending@ngo.org", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        authenticateAs(pendingNgoUser);
        when(userRepository.findById(pendingNgoUser.getId())).thenReturn(Optional.of(pendingNgoUser));
        when(organisationRepository.findById(pendingNgo.getId())).thenReturn(Optional.of(pendingNgo));
        assertThrows(AccessDeniedException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest("any-token")));

        // PLATFORM_ADMIN and org-less user rejected with 403
        User admin = createUser(null, "admin@foodloop.org", UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE);
        authenticateAs(admin);
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
        assertThrows(AccessDeniedException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest("any-token")));

        User orgless = createUser(null, "noorg@foodloop.org", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        when(userRepository.findById(orgless.getId())).thenReturn(Optional.of(orgless));
        CustomUserDetails orglessDetails = new CustomUserDetails(
                orgless.getId(), orgless.getEmail(), "hash", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                null, null, null, Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(orglessDetails, null, orglessDetails.getAuthorities())
        );
        assertThrows(AccessDeniedException.class,
                () -> verificationService.generateVerificationToken(confirmedPickup.getId()));
    }

    @Test
    @DisplayName("Revalidates live DB User status/role/org against stale ACTIVE JWT claims")
    void revalidatesLiveDatabaseUserStatusAndClaims() {
        UUID pickupId = UUID.randomUUID();
        CustomUserDetails staleActiveJwtNgo = new CustomUserDetails(
                ngoUser.getId(), ngoUser.getEmail(), "pwd",
                UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                verifiedNgo.getId(), verifiedNgo.getName(), OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(staleActiveJwtNgo, null, staleActiveJwtNgo.getAuthorities())
        );

        // User deactivated in DB after JWT issuance
        User inactiveInDb = createUser(verifiedNgo, "ngo@hands.org", UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE);
        ReflectionTestUtils.setField(inactiveInDb, "id", ngoUser.getId());
        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(inactiveInDb));
        assertThrows(DisabledException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest("token")));

        // User locked in DB after JWT issuance
        User lockedInDb = createUser(verifiedNgo, "ngo@hands.org", UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED);
        ReflectionTestUtils.setField(lockedInDb, "id", ngoUser.getId());
        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(lockedInDb));
        assertThrows(LockedException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest("token")));

        // Same live DB lock check blocks provider QR generation despite stale ACTIVE JWT
        CustomUserDetails staleActiveJwtProv = new CustomUserDetails(
                providerUser.getId(), providerUser.getEmail(), "pwd",
                UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                verifiedProvider.getId(), verifiedProvider.getName(), OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(staleActiveJwtProv, null, staleActiveJwtProv.getAuthorities())
        );
        User lockedProvInDb = createUser(verifiedProvider, "prov@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED);
        ReflectionTestUtils.setField(lockedProvInDb, "id", providerUser.getId());
        when(userRepository.findById(providerUser.getId())).thenReturn(Optional.of(lockedProvInDb));
        assertThrows(LockedException.class, () -> verificationService.generateVerificationToken(pickupId));

        // Stale JWT claiming NGO org when DB user is now PLATFORM_ADMIN with no org is rejected
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(staleActiveJwtNgo, null, staleActiveJwtNgo.getAuthorities())
        );
        User adminNowInDb = createUser(null, "ngo@hands.org", UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(adminNowInDb, "id", ngoUser.getId());
        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(adminNowInDb));
        assertThrows(AccessDeniedException.class,
                () -> verificationService.verifyCollection(new VerifyCollectionRequest("token")));
    }
}
