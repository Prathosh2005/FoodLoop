package com.foodloop.backend.verification.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.notification.service.NotificationService;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Service handling secure one-time QR verification token generation (by verified providers)
 * and atomic collection verification + pickup completion (by verified NGOs).
 *
 * <p>All write transactions strictly follow canonical lock ordering:
 * {@code FoodDonation -> DonationRequest -> Pickup -> PickupVerificationToken}
 * using scalar preflights to avoid Hibernate L1-cache stale reads.</p>
 */
@Service
public class CollectionVerificationService {

    public static final int TOKEN_ENTROPY_BYTES = 32; // 256 bits
    public static final String GENERIC_VERIFICATION_ERROR =
            "Invalid, expired, or unusable collection verification token";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    private final PickupVerificationTokenRepository tokenRepository;
    private final CollectionVerificationRepository collectionVerificationRepository;
    private final PickupRepository pickupRepository;
    private final DonationRequestRepository donationRequestRepository;
    private final FoodDonationRepository foodDonationRepository;
    private final OrganisationRepository organisationRepository;
    private final UserRepository userRepository;
    private final OrganisationVerificationService organisationVerificationService;
    private final NotificationService notificationService;
    private final Clock clock;
    private final long tokenExpirationMinutes;

    public CollectionVerificationService(
            PickupVerificationTokenRepository tokenRepository,
            CollectionVerificationRepository collectionVerificationRepository,
            PickupRepository pickupRepository,
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            UserRepository userRepository,
            OrganisationVerificationService organisationVerificationService
    ) {
        this(
                tokenRepository,
                collectionVerificationRepository,
                pickupRepository,
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                userRepository,
                organisationVerificationService,
                Clock.systemDefaultZone(),
                30L,
                null
        );
    }

    public CollectionVerificationService(
            PickupVerificationTokenRepository tokenRepository,
            CollectionVerificationRepository collectionVerificationRepository,
            PickupRepository pickupRepository,
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            UserRepository userRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock,
            long tokenExpirationMinutes
    ) {
        this(
                tokenRepository,
                collectionVerificationRepository,
                pickupRepository,
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                userRepository,
                organisationVerificationService,
                clock,
                tokenExpirationMinutes,
                null
        );
    }

    @Autowired
    public CollectionVerificationService(
            PickupVerificationTokenRepository tokenRepository,
            CollectionVerificationRepository collectionVerificationRepository,
            PickupRepository pickupRepository,
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            UserRepository userRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock,
            @Value("${foodloop.pickup.qr-token.expiration-minutes:30}") long tokenExpirationMinutes,
            NotificationService notificationService
    ) {
        if (tokenExpirationMinutes <= 0) {
            throw new IllegalArgumentException("QR token expiration minutes must be positive");
        }
        this.tokenRepository = tokenRepository;
        this.collectionVerificationRepository = collectionVerificationRepository;
        this.pickupRepository = pickupRepository;
        this.donationRequestRepository = donationRequestRepository;
        this.foodDonationRepository = foodDonationRepository;
        this.organisationRepository = organisationRepository;
        this.userRepository = userRepository;
        this.organisationVerificationService = organisationVerificationService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
        this.tokenExpirationMinutes = tokenExpirationMinutes;
        this.notificationService = notificationService;
    }

    /**
     * Generates a single-use QR verification token for an {@link PickupStatus#IN_PROGRESS} pickup
     * owned by the authenticated, verified provider organisation. Replaces any previous active token.
     */
    @Transactional
    public GenerateVerificationTokenResponse generateVerificationToken(UUID pickupId) {
        if (pickupId == null) {
            throw new IllegalArgumentException("Pickup ID cannot be null");
        }

        AuthenticatedActor providerActor = resolveAuthenticatedVerifiedActor(
                OrganisationType.PROVIDER,
                "Only PROVIDER organisations can generate pickup verification QR tokens"
        );

        PickupReferenceIds refs = pickupRepository.findReferenceIdsById(pickupId)
                .orElseThrow(() -> new PickupNotFoundException(pickupId));
        UUID requestId = refs.getDonationRequestId();
        UUID donationId = refs.getFoodDonationId();
        if (requestId == null || donationId == null) {
            throw new PickupNotFoundException(pickupId);
        }

        // Canonical lock order: 1. FoodDonation -> 2. DonationRequest -> 3. Pickup
        FoodDonation lockedDonation = foodDonationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new FoodDonationNotFoundException(donationId));
        DonationRequest lockedRequest = donationRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));
        Pickup lockedPickup = pickupRepository.findByIdForUpdate(pickupId)
                .orElseThrow(() -> new PickupNotFoundException(pickupId));

        if (lockedPickup.getDonationRequest() == null
                || !lockedPickup.getDonationRequest().getId().equals(lockedRequest.getId())) {
            throw new PickupConflictException("Pickup is no longer associated with the expected donation request");
        }
        if (lockedRequest.getFoodDonation() == null
                || !lockedRequest.getFoodDonation().getId().equals(lockedDonation.getId())) {
            throw new PickupConflictException("Donation request is no longer associated with the expected food donation");
        }

        Organisation owningProvider = lockedDonation.getProviderOrganisation();
        if (owningProvider == null || !owningProvider.getId().equals(providerActor.organisation().getId())) {
            throw new PickupNotFoundException(pickupId);
        }

        if (lockedRequest.getStatus() != DonationRequestStatus.APPROVED
                || lockedDonation.getStatus() == DonationStatus.CANCELLED) {
            throw new PickupConflictException("Pickup parent records are no longer eligible for collection verification");
        }

        if (lockedPickup.getStatus() != PickupStatus.IN_PROGRESS) {
            throw new InvalidPickupOperationException(
                    "QR verification token can only be generated for IN_PROGRESS pickups. Current status: "
                            + lockedPickup.getStatus()
            );
        }

        if (collectionVerificationRepository.existsByPickupId(pickupId)) {
            throw new PickupConflictException("Pickup collection has already been verified");
        }

        Organisation ngoOrg = lockedRequest.getNgoOrganisation();
        if (ngoOrg == null || !organisationVerificationService.isVerified(ngoOrg.getId())) {
            throw new InvalidPickupOperationException(
                    "Cannot generate verification token because the participating NGO organisation is not verified"
            );
        }

        LocalDateTime now = LocalDateTime.now(clock);
        List<PickupVerificationToken> activeTokens = tokenRepository.findActiveByPickupIdForUpdate(pickupId);
        if (!activeTokens.isEmpty()) {
            for (PickupVerificationToken activeToken : activeTokens) {
                activeToken.markReplaced(now);
            }
            tokenRepository.saveAllAndFlush(activeTokens);
        }

        String rawToken = generateRawToken();
        String tokenHash = sha256Hex(rawToken);
        LocalDateTime expiresAt = now.plusMinutes(tokenExpirationMinutes);

        PickupVerificationToken tokenEntity = new PickupVerificationToken(
                lockedPickup,
                providerActor.user(),
                tokenHash,
                expiresAt
        );
        tokenRepository.saveAndFlush(tokenEntity);

        return new GenerateVerificationTokenResponse(
                lockedPickup.getId(),
                rawToken,
                expiresAt,
                tokenExpirationMinutes,
                lockedPickup.getStatus()
        );
    }

    /**
     * Atomically verifies a one-time QR token presented by an authorised, verified NGO user,
     * consumes the token, completes the pickup, and records a permanent {@link CollectionVerification}.
     */
    @Transactional
    public CollectionVerificationResponse verifyCollection(VerifyCollectionRequest requestDto) {
        AuthenticatedActor ngoActor = resolveAuthenticatedVerifiedActor(
                OrganisationType.NGO,
                "Only NGO organisations can verify food collection"
        );

        if (requestDto == null
                || requestDto.getVerificationToken() == null
                || requestDto.getVerificationToken().isBlank()) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        String submittedHash = sha256Hex(requestDto.getVerificationToken());
        PickupVerificationTokenReference ref = tokenRepository.findReferenceByTokenHash(submittedHash)
                .orElseThrow(() -> new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR));

        UUID tokenId = ref.getTokenId();
        UUID pickupId = ref.getPickupId();
        UUID requestId = ref.getDonationRequestId();
        UUID donationId = ref.getFoodDonationId();
        if (tokenId == null || pickupId == null || requestId == null || donationId == null) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        // Canonical lock order: 1. FoodDonation -> 2. DonationRequest -> 3. Pickup -> 4. PickupVerificationToken
        FoodDonation lockedDonation = foodDonationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR));
        DonationRequest lockedRequest = donationRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR));
        Pickup lockedPickup = pickupRepository.findByIdForUpdate(pickupId)
                .orElseThrow(() -> new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR));
        PickupVerificationToken lockedToken = tokenRepository.findByIdForUpdate(tokenId)
                .orElseThrow(() -> new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR));

        if (!isHierarchyConsistent(lockedDonation, lockedRequest, lockedPickup, lockedToken)) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        Organisation requestNgo = lockedRequest.getNgoOrganisation();
        if (requestNgo == null || !requestNgo.getId().equals(ngoActor.organisation().getId())) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        if (!constantTimeHashEquals(submittedHash, lockedToken.getTokenHash())) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        if (lockedToken.getStatus() != PickupVerificationTokenStatus.ACTIVE) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (lockedToken.getExpiresAt() == null || !lockedToken.getExpiresAt().isAfter(now)) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        if (lockedRequest.getStatus() != DonationRequestStatus.APPROVED
                || lockedDonation.getStatus() == DonationStatus.CANCELLED
                || lockedPickup.getStatus() != PickupStatus.IN_PROGRESS
                || lockedPickup.getActualCollectedAt() != null
                || collectionVerificationRepository.existsByPickupId(lockedPickup.getId())) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        Organisation providerOrg = lockedDonation.getProviderOrganisation();
        if (providerOrg == null || !organisationVerificationService.isVerified(providerOrg.getId())) {
            throw new InvalidPickupOperationException(GENERIC_VERIFICATION_ERROR);
        }

        lockedToken.markConsumed(now);
        tokenRepository.saveAndFlush(lockedToken);

        lockedPickup.markCompleted(now);
        Pickup completedPickup = pickupRepository.saveAndFlush(lockedPickup);

        CollectionVerification verification = new CollectionVerification(
                completedPickup,
                lockedToken,
                ngoActor.user(),
                ngoActor.organisation(),
                providerOrg,
                now
        );
        CollectionVerification savedVerification = collectionVerificationRepository.saveAndFlush(verification);
        if (notificationService != null) {
            notificationService.notifyPickupCompleted(savedVerification);
        }

        return CollectionVerificationResponse.fromEntity(savedVerification);
    }

    private boolean isHierarchyConsistent(
            FoodDonation donation,
            DonationRequest request,
            Pickup pickup,
            PickupVerificationToken token
    ) {
        return token.getPickup() != null
                && token.getPickup().getId().equals(pickup.getId())
                && pickup.getDonationRequest() != null
                && pickup.getDonationRequest().getId().equals(request.getId())
                && request.getFoodDonation() != null
                && request.getFoodDonation().getId().equals(donation.getId());
    }

    private AuthenticatedActor resolveAuthenticatedVerifiedActor(
            OrganisationType expectedType,
            String wrongTypeMessage
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized: Authentication required");
        }

        if (!userDetails.isAccountNonLocked()) {
            throw new LockedException("User account is locked");
        }

        if (!userDetails.isEnabled()) {
            throw new DisabledException("User account is inactive");
        }

        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userDetails.getId()));

        if (user.getStatus() == UserStatus.LOCKED) {
            throw new LockedException("User account is locked");
        }

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("User account is inactive");
        }

        if (user.getRole() == UserRole.PLATFORM_ADMIN) {
            throw new AccessDeniedException("PLATFORM_ADMIN accounts cannot participate in collection verification");
        }

        UUID organisationId = user.getOrganization() != null ? user.getOrganization().getId() : null;
        if (organisationId == null) {
            throw new AccessDeniedException("Authenticated user is not associated with an organisation");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        if (organisation.getType() != expectedType) {
            throw new AccessDeniedException(wrongTypeMessage);
        }

        organisationVerificationService.validateOrganisationCanParticipate(organisation.getId());

        return new AuthenticatedActor(user, organisation);
    }

    static String generateRawToken() {
        byte[] entropy = new byte[TOKEN_ENTROPY_BYTES];
        SECURE_RANDOM.nextBytes(entropy);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
    }

    static String sha256Hex(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HEX_FORMAT.formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }

    static boolean constantTimeHashEquals(String expectedHex, String actualHex) {
        if (expectedHex == null || actualHex == null) {
            return false;
        }
        try {
            byte[] expectedBytes = HEX_FORMAT.parseHex(expectedHex);
            byte[] actualBytes = HEX_FORMAT.parseHex(actualHex);
            return MessageDigest.isEqual(expectedBytes, actualBytes);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private record AuthenticatedActor(User user, Organisation organisation) {
    }
}
