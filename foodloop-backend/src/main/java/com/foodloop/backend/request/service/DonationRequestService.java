package com.foodloop.backend.request.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.DuplicateResourceException;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.notification.service.NotificationService;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.request.dto.CreateDonationRequest;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.dto.DonationRequestSummaryResponse;
import com.foodloop.backend.request.dto.RejectDonationRequest;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.DonationRequestNotFoundException;
import com.foodloop.backend.request.exception.InsufficientDonationQuantityException;
import com.foodloop.backend.request.exception.InvalidDonationRequestException;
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

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Service orchestrating donation request submission, viewing, cancellation (by verified NGOs),
 * and incoming request listing, approval (with pessimistic locking), and rejection (by verified PROVIDERs).
 */
@Service
public class DonationRequestService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;

    private static final Set<DonationRequestStatus> ACTIVE_REQUEST_STATUSES =
            EnumSet.of(DonationRequestStatus.PENDING, DonationRequestStatus.APPROVED);

    private final DonationRequestRepository donationRequestRepository;
    private final FoodDonationRepository foodDonationRepository;
    private final OrganisationRepository organisationRepository;
    private final OrganisationVerificationService organisationVerificationService;
    private final NotificationService notificationService;
    private final Clock clock;

    public DonationRequestService(
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService
    ) {
        this(
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                Clock.systemDefaultZone(),
                null
        );
    }

    public DonationRequestService(
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock
    ) {
        this(
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                clock,
                null
        );
    }

    @Autowired
    public DonationRequestService(
            DonationRequestRepository donationRequestRepository,
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock,
            NotificationService notificationService
    ) {
        this.donationRequestRepository = donationRequestRepository;
        this.foodDonationRepository = foodDonationRepository;
        this.organisationRepository = organisationRepository;
        this.organisationVerificationService = organisationVerificationService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
        this.notificationService = notificationService;
    }

    /**
     * Submits a new PENDING donation request from an authenticated, verified NGO against an
     * available, non-expired donation posted by a verified provider.
     * Acquires a pessimistic write lock on the donation row to prevent concurrent duplicate active requests.
     */
    @Transactional
    public DonationRequestResponse submitDonationRequest(UUID donationId, CreateDonationRequest requestDto) {
        if (donationId == null) {
            throw new IllegalArgumentException("Donation ID cannot be null");
        }
        if (requestDto == null) {
            throw new InvalidDonationRequestException("Donation request payload cannot be null");
        }

        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can submit donation requests"
        );

        FoodDonation donation = foodDonationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new FoodDonationNotFoundException(donationId));

        Organisation providerOrg = donation.getProviderOrganisation();
        if (providerOrg == null
                || providerOrg.getType() != OrganisationType.PROVIDER
                || !organisationVerificationService.isVerified(providerOrg.getId())) {
            throw new FoodDonationNotFoundException(donationId);
        }

        if (donation.getStatus() == DonationStatus.DRAFT) {
            throw new FoodDonationNotFoundException(donationId);
        }

        if (donation.getStatus() != DonationStatus.AVAILABLE) {
            throw new InvalidDonationRequestException(
                    "Donation is not available for requests. Current status: " + donation.getStatus()
            );
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (donation.getAvailableUntil() == null || !donation.getAvailableUntil().isAfter(now)) {
            throw new InvalidDonationRequestException("Cannot submit request for an expired donation");
        }

        BigDecimal requestedQuantity = requestDto.getRequestedQuantity();
        if (requestedQuantity == null || requestedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidDonationRequestException("Requested quantity must be greater than zero");
        }

        if (requestedQuantity.compareTo(donation.getQuantity()) > 0) {
            throw new InvalidDonationRequestException(
                    "Requested quantity (" + requestedQuantity + ") exceeds total donation quantity ("
                            + donation.getQuantity() + ")"
            );
        }

        QuantityUnit unit = requestDto.getQuantityUnit() != null
                ? requestDto.getQuantityUnit()
                : donation.getQuantityUnit();
        if (unit != donation.getQuantityUnit()) {
            throw new InvalidDonationRequestException(
                    "Requested quantity unit " + unit + " is incompatible with donation unit "
                            + donation.getQuantityUnit()
            );
        }

        boolean hasActiveRequest = donationRequestRepository.existsByFoodDonationIdAndNgoOrganisationIdAndStatusIn(
                donation.getId(),
                ngoOrg.getId(),
                ACTIVE_REQUEST_STATUSES
        );
        if (hasActiveRequest) {
            throw new DuplicateResourceException(
                    "Your organisation already has an active request for this donation"
            );
        }

        BigDecimal alreadyApproved = donationRequestRepository.sumApprovedQuantityByDonationId(donation.getId());
        BigDecimal remainingQuantity = FoodDonationResponse.calculateRemainingQuantity(
                donation.getQuantity(),
                alreadyApproved
        );
        if (requestedQuantity.compareTo(remainingQuantity) > 0) {
            throw new InsufficientDonationQuantityException(
                    "Insufficient remaining donation quantity. Requested: " + requestedQuantity
                            + ", Remaining: " + remainingQuantity
            );
        }

        String sanitizedMessage = normalizeOptionalText(requestDto.getMessage());

        DonationRequest donationRequest = new DonationRequest(
                donation,
                ngoOrg,
                requestedQuantity,
                unit,
                DonationRequestStatus.PENDING,
                sanitizedMessage,
                null
        );

        DonationRequest saved = donationRequestRepository.save(donationRequest);
        if (notificationService != null) {
            notificationService.notifyDonationRequestCreated(saved);
        }
        return DonationRequestResponse.fromEntity(saved);
    }

    /**
     * Retrieves paginated donation requests belonging to the authenticated, verified NGO organisation.
     */
    @Transactional(readOnly = true)
    public PagedResponse<DonationRequestSummaryResponse> getMyRequests(
            DonationRequestStatus status,
            int page,
            int size
    ) {
        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can view their donation requests"
        );
        Pageable pageable = createPageable(page, size);

        Page<DonationRequest> requestPage = status != null
                ? donationRequestRepository.findByNgoOrganisationIdAndStatus(ngoOrg.getId(), status, pageable)
                : donationRequestRepository.findByNgoOrganisationId(ngoOrg.getId(), pageable);

        return PagedResponse.fromPage(requestPage.map(DonationRequestSummaryResponse::fromEntity));
    }

    /**
     * Retrieves a single donation request owned by the authenticated, verified NGO organisation.
     * Returns 404 when not found or owned by another NGO.
     */
    @Transactional(readOnly = true)
    public DonationRequestResponse getMyRequestById(UUID requestId) {
        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can view donation requests"
        );
        if (requestId == null) {
            throw new IllegalArgumentException("Request ID cannot be null");
        }

        DonationRequest request = donationRequestRepository
                .findByIdAndNgoOrganisationIdWithDetails(requestId, ngoOrg.getId())
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));

        return DonationRequestResponse.fromEntity(request);
    }

    /**
     * Cancels a PENDING donation request owned by the authenticated, verified NGO organisation.
     */
    @Transactional
    public DonationRequestResponse cancelRequest(UUID requestId) {
        Organisation ngoOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.NGO,
                "Only NGO organisations can cancel donation requests"
        );
        if (requestId == null) {
            throw new IllegalArgumentException("Request ID cannot be null");
        }

        DonationRequest request = donationRequestRepository
                .findByIdAndNgoOrganisationIdWithDetails(requestId, ngoOrg.getId())
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));

        if (request.getStatus() != DonationRequestStatus.PENDING) {
            throw new InvalidDonationRequestException(
                    "Only PENDING requests can be cancelled. Current status: " + request.getStatus()
            );
        }

        try {
            request.transitionStatus(DonationRequestStatus.CANCELLED);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new InvalidDonationRequestException(ex.getMessage(), ex);
        }

        DonationRequest saved = donationRequestRepository.save(request);
        if (notificationService != null) {
            notificationService.notifyDonationRequestCancelled(saved);
        }
        return DonationRequestResponse.fromEntity(saved);
    }

    /**
     * Lists incoming donation requests for a donation owned by the authenticated, verified PROVIDER.
     */
    @Transactional(readOnly = true)
    public PagedResponse<DonationRequestSummaryResponse> getRequestsForDonation(
            UUID donationId,
            DonationRequestStatus status,
            int page,
            int size
    ) {
        Organisation providerOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.PROVIDER,
                "Only PROVIDER organisations can view incoming donation requests"
        );
        if (donationId == null) {
            throw new IllegalArgumentException("Donation ID cannot be null");
        }

        FoodDonation donation = foodDonationRepository.findById(donationId)
                .orElseThrow(() -> new FoodDonationNotFoundException(donationId));

        if (donation.getProviderOrganisation() == null
                || !donation.getProviderOrganisation().getId().equals(providerOrg.getId())) {
            throw new FoodDonationNotFoundException(donationId);
        }

        Pageable pageable = createPageable(page, size);
        Page<DonationRequest> requestPage = status != null
                ? donationRequestRepository.findByFoodDonationIdAndStatus(donationId, status, pageable)
                : donationRequestRepository.findByFoodDonationId(donationId, pageable);

        return PagedResponse.fromPage(requestPage.map(DonationRequestSummaryResponse::fromEntity));
    }

    /**
     * Approves a PENDING donation request inside a transaction using a scalar preflight lookup
     * followed by canonical PESSIMISTIC_WRITE lock acquisition: FoodDonation -> DonationRequest.
     * Prevents Hibernate L1 stale reads, prevents concurrent over-reservation, and transitions the
     * donation to FULLY_RESERVED when total approved quantity equals total donation quantity.
     */
    @Transactional
    public DonationRequestResponse approveRequest(UUID requestId) {
        Organisation providerOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.PROVIDER,
                "Only PROVIDER organisations can approve donation requests"
        );
        if (requestId == null) {
            throw new IllegalArgumentException("Request ID cannot be null");
        }

        UUID donationId = donationRequestRepository.findFoodDonationIdById(requestId)
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));

        // Canonical lock order: 1. FoodDonation -> 2. DonationRequest
        FoodDonation lockedDonation = foodDonationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new FoodDonationNotFoundException(donationId));
        DonationRequest lockedRequest = donationRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));

        if (lockedRequest.getFoodDonation() == null
                || !lockedRequest.getFoodDonation().getId().equals(lockedDonation.getId())) {
            throw new InvalidDonationRequestException(
                    "Donation request is no longer associated with the expected food donation"
            );
        }

        if (lockedDonation.getProviderOrganisation() == null
                || !lockedDonation.getProviderOrganisation().getId().equals(providerOrg.getId())) {
            throw new DonationRequestNotFoundException(requestId);
        }

        if (lockedDonation.getStatus() == DonationStatus.FULLY_RESERVED) {
            throw new InsufficientDonationQuantityException(
                    "Insufficient remaining donation quantity: donation is already fully reserved"
            );
        }

        if (lockedDonation.getStatus() != DonationStatus.AVAILABLE) {
            throw new InvalidDonationRequestException(
                    "Cannot approve request because donation is not AVAILABLE. Current status: "
                            + lockedDonation.getStatus()
            );
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (lockedDonation.getAvailableUntil() == null || !lockedDonation.getAvailableUntil().isAfter(now)) {
            throw new InvalidDonationRequestException("Cannot approve request for an expired donation");
        }

        if (lockedRequest.getStatus() != DonationRequestStatus.PENDING) {
            throw new InvalidDonationRequestException(
                    "Only PENDING requests can be approved. Current status: " + lockedRequest.getStatus()
            );
        }

        if (lockedRequest.getQuantityUnit() != lockedDonation.getQuantityUnit()) {
            throw new InvalidDonationRequestException(
                    "Request quantity unit does not match donation quantity unit"
            );
        }

        BigDecimal alreadyApproved = donationRequestRepository.sumApprovedQuantityByDonationId(lockedDonation.getId());
        if (alreadyApproved == null) {
            alreadyApproved = BigDecimal.ZERO;
        }

        BigDecimal remainingQuantity = lockedDonation.getQuantity().subtract(alreadyApproved);
        if (lockedRequest.getRequestedQuantity().compareTo(remainingQuantity) > 0) {
            throw new InsufficientDonationQuantityException(
                    "Insufficient remaining donation quantity. Requested: " + lockedRequest.getRequestedQuantity()
                            + ", Remaining: " + remainingQuantity
            );
        }

        try {
            lockedRequest.transitionStatus(DonationRequestStatus.APPROVED);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new InvalidDonationRequestException(ex.getMessage(), ex);
        }

        DonationRequest savedRequest = donationRequestRepository.saveAndFlush(lockedRequest);

        BigDecimal newApprovedTotal = alreadyApproved.add(lockedRequest.getRequestedQuantity());
        if (newApprovedTotal.compareTo(lockedDonation.getQuantity()) >= 0) {
            lockedDonation.transitionStatus(DonationStatus.FULLY_RESERVED);
            foodDonationRepository.save(lockedDonation);
        }

        if (notificationService != null) {
            notificationService.notifyDonationRequestApproved(savedRequest);
        }

        return DonationRequestResponse.fromEntity(savedRequest);
    }

    /**
     * Rejects a PENDING donation request owned by the authenticated, verified PROVIDER organisation.
     * Does not modify reserved quantities.
     */
    @Transactional
    public DonationRequestResponse rejectRequest(UUID requestId, RejectDonationRequest rejectDto) {
        Organisation providerOrg = resolveAuthenticatedVerifiedOrganisation(
                OrganisationType.PROVIDER,
                "Only PROVIDER organisations can reject donation requests"
        );
        if (requestId == null) {
            throw new IllegalArgumentException("Request ID cannot be null");
        }

        DonationRequest request = donationRequestRepository.findByIdWithDetails(requestId)
                .orElseThrow(() -> new DonationRequestNotFoundException(requestId));

        FoodDonation associatedDonation = request.getFoodDonation();
        if (associatedDonation == null
                || associatedDonation.getProviderOrganisation() == null
                || !associatedDonation.getProviderOrganisation().getId().equals(providerOrg.getId())) {
            throw new DonationRequestNotFoundException(requestId);
        }

        if (request.getStatus() != DonationRequestStatus.PENDING) {
            throw new InvalidDonationRequestException(
                    "Only PENDING requests can be rejected. Current status: " + request.getStatus()
            );
        }

        try {
            request.transitionStatus(DonationRequestStatus.REJECTED);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new InvalidDonationRequestException(ex.getMessage(), ex);
        }

        if (rejectDto != null) {
            request.setProviderResponse(normalizeOptionalText(rejectDto.getProviderResponse()));
        }

        DonationRequest saved = donationRequestRepository.save(request);
        if (notificationService != null) {
            notificationService.notifyDonationRequestRejected(saved);
        }
        return DonationRequestResponse.fromEntity(saved);
    }

    private Organisation resolveAuthenticatedVerifiedOrganisation(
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

        if (userDetails.getRole() == UserRole.PLATFORM_ADMIN) {
            throw new AccessDeniedException("PLATFORM_ADMIN accounts cannot participate in donation request workflows");
        }

        UUID organisationId = userDetails.getOrganizationId();
        if (organisationId == null) {
            throw new AccessDeniedException("Authenticated user is not associated with an organisation");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        if (organisation.getType() != expectedType) {
            throw new AccessDeniedException(wrongTypeMessage);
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

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
