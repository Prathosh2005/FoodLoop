package com.foodloop.backend.pickup.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.notification.service.NotificationService;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Service managing food pickup scheduling, listing, confirmation, rescheduling, starting,
 * cancellation, and failure recording.
 * All write operations strictly enforce canonical lock ordering:
 * {@code FoodDonation -> DonationRequest -> Pickup}.
 * Completion ({@link PickupStatus#COMPLETED}) and {@code actualCollectedAt} are reserved
 * exclusively for Module 6 QR verification.
 */
@Service
public class PickupService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_TEXT_LENGTH = 500;

    private final PickupRepository pickupRepository;
    private final DonationRequestRepository donationRequestRepository;
    private final FoodDonationRepository foodDonationRepository;
    private final OrganisationRepository organisationRepository;
    private final OrganisationVerificationService organisationVerificationService;
    private final NotificationService notificationService;
    private final Clock clock;

    public PickupService(
            PickupRepository pickupRepository,
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService
    ) {
        this(
                pickupRepository,
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                Clock.systemDefaultZone(),
                null
        );
    }

    public PickupService(
            PickupRepository pickupRepository,
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock
    ) {
        this(
                pickupRepository,
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                clock,
                null
        );
    }

    @Autowired
    public PickupService(
            PickupRepository pickupRepository,
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock,
            NotificationService notificationService
    ) {
        this.pickupRepository = pickupRepository;
        this.donationRequestRepository = donationRequestRepository;
        this.foodDonationRepository = foodDonationRepository;
        this.organisationRepository = organisationRepository;
        this.organisationVerificationService = organisationVerificationService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
        this.notificationService = notificationService;
    }

    /**
     * NGO schedules a pickup for one of its APPROVED donation requests.
     * Acquires pessimistic locks in canonical order: FoodDonation -> DonationRequest.
     */
    @Transactional
    public PickupResponse schedulePickup(UUID requestId, SchedulePickupRequest requestDto) {
        if (requestId == null) {
            throw new IllegalArgumentException("Donation request ID cannot be null");
        }
        if (requestDto == null) {
            throw new InvalidPickupOperationException("Schedule pickup payload cannot be null");
        }

        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can schedule pickups"
        );

        UUID donationId = donationRequestRepository.findFoodDonationIdById(requestId)
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));

        // Canonical lock order: 1. FoodDonation -> 2. DonationRequest
        FoodDonation lockedDonation = foodDonationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new FoodDonationNotFoundException(donationId));
        DonationRequest lockedRequest = donationRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));

        if (lockedRequest.getFoodDonation() == null
                || !lockedRequest.getFoodDonation().getId().equals(lockedDonation.getId())) {
            throw new PickupConflictException(
                    "Donation request is no longer associated with the expected food donation"
            );
        }

        if (lockedRequest.getNgoOrganisation() == null
                || !lockedRequest.getNgoOrganisation().getId().equals(ngoOrg.getId())) {
            throw new DonationRequestNotFoundException(requestId);
        }

        validateDonationActiveAndNotExpired(lockedDonation);

        if (lockedRequest.getStatus() != DonationRequestStatus.APPROVED) {
            throw new InvalidPickupOperationException(
                    "Only APPROVED donation requests can be scheduled for pickup. Current status: "
                            + lockedRequest.getStatus()
            );
        }

        Organisation providerOrg = lockedDonation.getProviderOrganisation();
        if (providerOrg == null || !organisationVerificationService.isVerified(providerOrg.getId())) {
            throw new InvalidPickupOperationException(
                    "Cannot schedule pickup because the provider organisation is not verified"
            );
        }

        validateScheduledTime(requestDto.getScheduledPickupAt(), lockedDonation);

        String collectionAddress = normalizeRequiredText(
                requestDto.getCollectionAddress(),
                "Collection address is required"
        );
        String instructions = normalizeOptionalText(requestDto.getPickupInstructions());

        if (pickupRepository.existsByDonationRequestIdAndStatusIn(requestId, PickupStatus.getBlockingStatuses())) {
            throw new PickupConflictException(
                    "An active or completed pickup already exists for this donation request"
            );
        }

        Pickup pickup = new Pickup(
                lockedRequest,
                requestDto.getScheduledPickupAt(),
                collectionAddress,
                instructions,
                PickupStatus.SCHEDULED,
                null
        );

        Pickup saved = pickupRepository.save(pickup);
        if (notificationService != null) {
            notificationService.notifyPickupScheduled(saved);
        }
        return PickupResponse.fromEntity(saved);
    }

    /**
     * List paginated pickups belonging to the authenticated, verified NGO.
     */
    @Transactional(readOnly = true)
    public PagedResponse<PickupSummaryResponse> getMyNgoPickups(PickupStatus status, int page, int size) {
        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can view NGO pickups"
        );
        Pageable pageable = createPageable(page, size);

        Page<Pickup> pickupPage = status != null
                ? pickupRepository.findByDonationRequestNgoOrganisationIdAndStatus(ngoOrg.getId(), status, pageable)
                : pickupRepository.findByDonationRequestNgoOrganisationId(ngoOrg.getId(), pageable);

        return PagedResponse.fromPage(pickupPage.map(PickupSummaryResponse::fromEntity));
    }

    /**
     * List paginated pickups belonging to the authenticated, verified Provider.
     */
    @Transactional(readOnly = true)
    public PagedResponse<PickupSummaryResponse> getMyProviderPickups(PickupStatus status, int page, int size) {
        Organisation providerOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.PROVIDER,
                "Only PROVIDER organisations can view provider pickups"
        );
        Pageable pageable = createPageable(page, size);

        Page<Pickup> pickupPage = status != null
                ? pickupRepository.findByDonationRequestFoodDonationProviderOrganisationIdAndStatus(
                        providerOrg.getId(), status, pageable)
                : pickupRepository.findByDonationRequestFoodDonationProviderOrganisationId(
                        providerOrg.getId(), pageable);

        return PagedResponse.fromPage(pickupPage.map(PickupSummaryResponse::fromEntity));
    }

    /**
     * View details of a pickup belonging to either the participating NGO or Provider organisation.
     * Returns 404 for non-participants.
     */
    @Transactional(readOnly = true)
    public PickupResponse getPickupById(UUID pickupId) {
        Organisation callerOrg = resolveAuthenticatedVerifiedAnyParticipantOrganisation();
        if (pickupId == null) {
            throw new IllegalArgumentException("Pickup ID cannot be null");
        }

        Pickup pickup = pickupRepository.findByIdWithDetails(pickupId)
                .orElseThrow(() -> new PickupNotFoundException(pickupId));

        verifyParticipantOwnership(pickup, callerOrg, pickupId);
        return PickupResponse.fromEntity(pickup);
    }

    /**
     * Provider confirms a SCHEDULED pickup (SCHEDULED -> CONFIRMED).
     */
    @Transactional
    public PickupResponse confirmPickup(UUID pickupId) {
        Organisation providerOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.PROVIDER,
                "Only PROVIDER organisations can confirm pickups"
        );
        LockedPickupContext ctx = lockOwnedPickupContext(pickupId, providerOrg, true, false);

        validateDonationActiveAndNotExpired(ctx.donation());
        validateCounterpartyVerified(ctx.request().getNgoOrganisation(), "NGO");

        if (ctx.pickup().getStatus() != PickupStatus.SCHEDULED) {
            throw new InvalidPickupOperationException(
                    "Only SCHEDULED pickups can be confirmed. Current status: " + ctx.pickup().getStatus()
            );
        }

        transitionPickup(ctx.pickup(), PickupStatus.CONFIRMED);
        Pickup saved = pickupRepository.save(ctx.pickup());
        if (notificationService != null) {
            notificationService.notifyPickupConfirmed(saved);
        }
        return PickupResponse.fromEntity(saved);
    }

    /**
     * NGO reschedules a CONFIRMED pickup back to SCHEDULED so the provider must confirm again.
     */
    @Transactional
    public PickupResponse reschedulePickup(UUID pickupId, ReschedulePickupRequest requestDto) {
        if (requestDto == null) {
            throw new InvalidPickupOperationException("Reschedule pickup payload cannot be null");
        }
        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can reschedule pickups"
        );
        LockedPickupContext ctx = lockOwnedPickupContext(pickupId, ngoOrg, false, true);

        validateDonationActiveAndNotExpired(ctx.donation());
        validateCounterpartyVerified(ctx.donation().getProviderOrganisation(), "provider");

        if (ctx.pickup().getStatus() != PickupStatus.CONFIRMED) {
            throw new InvalidPickupOperationException(
                    "Only CONFIRMED pickups can be rescheduled. Current status: " + ctx.pickup().getStatus()
            );
        }

        validateScheduledTime(requestDto.getScheduledPickupAt(), ctx.donation());

        ctx.pickup().setScheduledPickupAt(requestDto.getScheduledPickupAt());
        String reason = normalizeOptionalText(requestDto.getReason());
        if (reason != null) {
            ctx.pickup().setStatusReason(reason);
        }
        transitionPickup(ctx.pickup(), PickupStatus.SCHEDULED);

        Pickup saved = pickupRepository.save(ctx.pickup());
        if (notificationService != null) {
            notificationService.notifyPickupRescheduled(saved);
        }
        return PickupResponse.fromEntity(saved);
    }

    /**
     * NGO starts a CONFIRMED pickup (CONFIRMED -> IN_PROGRESS).
     */
    @Transactional
    public PickupResponse startPickup(UUID pickupId) {
        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can start pickups"
        );
        LockedPickupContext ctx = lockOwnedPickupContext(pickupId, ngoOrg, false, true);

        validateDonationActiveAndNotExpired(ctx.donation());
        validateCounterpartyVerified(ctx.donation().getProviderOrganisation(), "provider");

        if (ctx.pickup().getStatus() != PickupStatus.CONFIRMED) {
            throw new InvalidPickupOperationException(
                    "Only CONFIRMED pickups can be started. Current status: " + ctx.pickup().getStatus()
            );
        }

        transitionPickup(ctx.pickup(), PickupStatus.IN_PROGRESS);
        Pickup saved = pickupRepository.save(ctx.pickup());
        if (notificationService != null) {
            notificationService.notifyPickupStarted(saved);
        }
        return PickupResponse.fromEntity(saved);
    }

    /**
     * Either participating organisation cancels a SCHEDULED or CONFIRMED pickup with a required reason.
     * Does not release approved donation request quantities.
     */
    @Transactional
    public PickupResponse cancelPickup(UUID pickupId, PickupStatusReasonRequest requestDto) {
        if (requestDto == null) {
            throw new InvalidPickupOperationException("Cancellation reason payload is required");
        }
        String reason = normalizeRequiredText(requestDto.getReason(), "Reason is required");

        Organisation callerOrg = resolveAuthenticatedVerifiedAnyParticipantOrganisation();
        LockedPickupContext ctx = lockOwnedPickupContext(pickupId, callerOrg, true, true);

        if (ctx.pickup().getStatus() != PickupStatus.SCHEDULED
                && ctx.pickup().getStatus() != PickupStatus.CONFIRMED) {
            throw new InvalidPickupOperationException(
                    "Only SCHEDULED or CONFIRMED pickups can be cancelled. Current status: "
                            + ctx.pickup().getStatus()
            );
        }

        ctx.pickup().setStatusReason(reason);
        transitionPickup(ctx.pickup(), PickupStatus.CANCELLED);
        Pickup saved = pickupRepository.save(ctx.pickup());
        if (notificationService != null) {
            notificationService.notifyPickupCancelled(saved, callerOrg);
        }
        return PickupResponse.fromEntity(saved);
    }

    /**
     * Either participating organisation records failure of a SCHEDULED, CONFIRMED, or IN_PROGRESS
     * pickup with a required reason. Does not release approved donation request quantities.
     */
    @Transactional
    public PickupResponse failPickup(UUID pickupId, PickupStatusReasonRequest requestDto) {
        if (requestDto == null) {
            throw new InvalidPickupOperationException("Failure reason payload is required");
        }
        String reason = normalizeRequiredText(requestDto.getReason(), "Reason is required");

        Organisation callerOrg = resolveAuthenticatedVerifiedAnyParticipantOrganisation();
        LockedPickupContext ctx = lockOwnedPickupContext(pickupId, callerOrg, true, true);

        PickupStatus current = ctx.pickup().getStatus();
        if (current != PickupStatus.SCHEDULED
                && current != PickupStatus.CONFIRMED
                && current != PickupStatus.IN_PROGRESS) {
            throw new InvalidPickupOperationException(
                    "Only SCHEDULED, CONFIRMED, or IN_PROGRESS pickups can be marked FAILED. Current status: "
                            + current
            );
        }

        ctx.pickup().setStatusReason(reason);
        transitionPickup(ctx.pickup(), PickupStatus.FAILED);
        Pickup saved = pickupRepository.save(ctx.pickup());
        if (notificationService != null) {
            notificationService.notifyPickupFailed(saved, callerOrg);
        }
        return PickupResponse.fromEntity(saved);
    }

    /**
     * Acquires pessimistic write locks in strict canonical order:
     * 1. FoodDonation -> 2. DonationRequest -> 3. Pickup.
     */
    private LockedPickupContext lockOwnedPickupContext(
            UUID pickupId,
            Organisation callerOrg,
            boolean allowProvider,
            boolean allowNgo
    ) {
        if (pickupId == null) {
            throw new IllegalArgumentException("Pickup ID cannot be null");
        }

        PickupReferenceIds referenceIds = pickupRepository.findReferenceIdsById(pickupId)
                .orElseThrow(() -> new PickupNotFoundException(pickupId));

        UUID requestId = referenceIds.getDonationRequestId();
        UUID donationId = referenceIds.getFoodDonationId();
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

        verifyRoleScopedOwnership(lockedDonation, lockedRequest, callerOrg, pickupId, allowProvider, allowNgo);

        if (lockedRequest.getStatus() != DonationRequestStatus.APPROVED) {
            throw new PickupConflictException(
                    "Donation request is no longer APPROVED. Current status: " + lockedRequest.getStatus()
            );
        }

        return new LockedPickupContext(lockedDonation, lockedRequest, lockedPickup);
    }

    private void verifyParticipantOwnership(Pickup pickup, Organisation callerOrg, UUID pickupId) {
        DonationRequest request = pickup.getDonationRequest();
        FoodDonation donation = request != null ? request.getFoodDonation() : null;
        verifyRoleScopedOwnership(donation, request, callerOrg, pickupId, true, true);
    }

    private void verifyRoleScopedOwnership(
            FoodDonation donation,
            DonationRequest request,
            Organisation callerOrg,
            UUID pickupId,
            boolean allowProvider,
            boolean allowNgo
    ) {
        Organisation providerOrg = donation != null ? donation.getProviderOrganisation() : null;
        Organisation ngoOrg = request != null ? request.getNgoOrganisation() : null;

        boolean isOwningProvider = allowProvider
                && providerOrg != null
                && providerOrg.getId().equals(callerOrg.getId());
        boolean isOwningNgo = allowNgo
                && ngoOrg != null
                && ngoOrg.getId().equals(callerOrg.getId());

        if (!isOwningProvider && !isOwningNgo) {
            throw new PickupNotFoundException(pickupId);
        }
    }

    private void validateDonationActiveAndNotExpired(FoodDonation donation) {
        if (donation.getStatus() == DonationStatus.CANCELLED) {
            throw new PickupConflictException("Parent donation has been cancelled");
        }
        if (donation.getStatus() != DonationStatus.AVAILABLE
                && donation.getStatus() != DonationStatus.FULLY_RESERVED) {
            throw new InvalidPickupOperationException(
                    "Parent donation is not eligible for pickup operations. Current status: "
                            + donation.getStatus()
            );
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (donation.getAvailableUntil() == null || !donation.getAvailableUntil().isAfter(now)) {
            throw new InvalidPickupOperationException("Cannot perform pickup operation on an expired donation");
        }
    }

    private void validateCounterpartyVerified(Organisation counterparty, String roleLabel) {
        if (counterparty == null || !organisationVerificationService.isVerified(counterparty.getId())) {
            throw new InvalidPickupOperationException(
                    "Cannot proceed because the participating " + roleLabel + " organisation is not verified"
            );
        }
    }

    private void validateScheduledTime(LocalDateTime scheduledPickupAt, FoodDonation donation) {
        if (scheduledPickupAt == null) {
            throw new InvalidPickupOperationException("Scheduled pickup time is required");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (!scheduledPickupAt.isAfter(now)) {
            throw new InvalidPickupOperationException("Scheduled pickup time must be in the future");
        }
        if (donation.getAvailableUntil() != null && scheduledPickupAt.isAfter(donation.getAvailableUntil())) {
            throw new InvalidPickupOperationException(
                    "Scheduled pickup time cannot be after the donation collection deadline ("
                            + donation.getAvailableUntil() + ")"
            );
        }
    }

    private void transitionPickup(Pickup pickup, PickupStatus targetStatus) {
        try {
            pickup.transitionStatus(targetStatus);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new InvalidPickupOperationException(ex.getMessage(), ex);
        }
    }

    private Organisation resolveAuthenticatedVerifiedOrganisation(
            OrganisationType expectedType,
            String wrongTypeMessage
    ) {
        Organisation organisation = resolveAuthenticatedVerifiedAnyParticipantOrganisation();
        if (organisation.getType() != expectedType) {
            throw new AccessDeniedException(wrongTypeMessage);
        }
        return organisation;
    }

    private Organisation resolveAuthenticatedVerifiedAnyParticipantOrganisation() {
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

        if (userDetails.getRole() == UserRole.PLATFORM_ADMIN) {
            throw new AccessDeniedException("PLATFORM_ADMIN accounts cannot participate in pickup operations");
        }

        UUID organisationId = userDetails.getOrganizationId();
        if (organisationId == null) {
            throw new AccessDeniedException("Authenticated user is not associated with an organisation");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        if (organisation.getType() != OrganisationType.NGO && organisation.getType() != OrganisationType.PROVIDER) {
            throw new AccessDeniedException("Only NGO or PROVIDER organisations can access pickup operations");
        }

        organisationVerificationService.validateOrganisationCanParticipate(organisation.getId());
        return organisation;
    }

    private Pageable createPageable(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    private String normalizeRequiredText(String value, String missingMessage) {
        if (value == null || value.isBlank()) {
            throw new InvalidPickupOperationException(missingMessage);
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw new InvalidPickupOperationException("Text exceeds maximum length of " + MAX_TEXT_LENGTH);
        }
        return trimmed;
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw new InvalidPickupOperationException("Text exceeds maximum length of " + MAX_TEXT_LENGTH);
        }
        return trimmed;
    }

    private record LockedPickupContext(FoodDonation donation, DonationRequest request, Pickup pickup) {
    }
}
