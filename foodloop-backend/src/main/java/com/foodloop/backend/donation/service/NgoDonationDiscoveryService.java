package com.foodloop.backend.donation.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.repository.DiscoverableFoodDonationResult;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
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
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Service providing authenticated and verified NGO organisations with paginated discovery
 * and detailed inspection of available food donations from verified providers.
 */
@Service
public class NgoDonationDiscoveryService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_KEYWORD_LENGTH = 200;
    public static final String DEFAULT_SORT_BY = "availableUntil";
    public static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "availableUntil", "quantity");

    private final FoodDonationRepository foodDonationRepository;
    private final OrganisationRepository organisationRepository;
    private final OrganisationVerificationService organisationVerificationService;
    private final DonationRequestRepository donationRequestRepository;
    private final Clock clock;

    public NgoDonationDiscoveryService(
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService
    ) {
        this(foodDonationRepository, organisationRepository, organisationVerificationService, null, Clock.systemDefaultZone());
    }

    public NgoDonationDiscoveryService(
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock
    ) {
        this(foodDonationRepository, organisationRepository, organisationVerificationService, null, clock);
    }

    @Autowired
    public NgoDonationDiscoveryService(
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService,
            DonationRequestRepository donationRequestRepository,
            Clock clock
    ) {
        this.foodDonationRepository = foodDonationRepository;
        this.organisationRepository = organisationRepository;
        this.organisationVerificationService = organisationVerificationService;
        this.donationRequestRepository = donationRequestRepository;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /**
     * Browse discoverable food donations for an authenticated, verified NGO organisation with
     * database-level filtering, sorting, and pagination.
     *
     * @param category        optional FoodCategory filter
     * @param keyword         optional keyword matched against title and description
     * @param minQuantity     optional minimum quantity filter (must be non-negative)
     * @param availableBefore optional collection deadline upper bound (inclusive)
     * @param page            zero-based page index
     * @param size            page size (1..50)
     * @param sortBy          whitelisted sort field (createdAt, availableUntil, quantity)
     * @param sortDirection   sort direction (ASC or DESC)
     * @return paginated donation response wrapper
     */
    @Transactional(readOnly = true)
    public PagedResponse<FoodDonationResponse> browseAvailableDonations(
            FoodCategory category,
            String keyword,
            BigDecimal minQuantity,
            LocalDateTime availableBefore,
            int page,
            int size,
            String sortBy,
            String sortDirection
    ) {
        resolveAuthenticatedVerifiedNgoOrganisation();

        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (minQuantity != null && minQuantity.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Minimum quantity cannot be negative");
        }

        String resolvedSortBy = resolveSortField(sortBy);
        Sort.Direction resolvedDirection = resolveSortDirection(sortDirection);
        String keywordPattern = buildKeywordPattern(keyword);

        Pageable pageable = PageRequest.of(page, size, Sort.by(resolvedDirection, resolvedSortBy));
        LocalDateTime now = LocalDateTime.now(clock);

        Page<DiscoverableFoodDonationResult> discoverablePage = foodDonationRepository.findDiscoverableDonations(
                now,
                category,
                keywordPattern,
                minQuantity,
                availableBefore,
                pageable
        );

        Page<FoodDonationResponse> resultPage = discoverablePage.map(result ->
                FoodDonationResponse.fromEntity(result.donation(), result.approvedQuantity())
        );

        return PagedResponse.fromPage(resultPage);
    }

    /**
     * Retrieve full safe details of a single currently discoverable donation for an authenticated,
     * verified NGO organisation.
     *
     * @param donationId unique identifier of the donation
     * @return FoodDonationResponse if discoverable with positive remaining quantity
     */
    @Transactional(readOnly = true)
    public FoodDonationResponse getDiscoverableDonationById(UUID donationId) {
        resolveAuthenticatedVerifiedNgoOrganisation();

        if (donationId == null) {
            throw new IllegalArgumentException("Donation ID cannot be null");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        FoodDonation donation = foodDonationRepository.findDiscoverableById(donationId, now)
                .orElseThrow(() -> new FoodDonationNotFoundException(donationId));

        BigDecimal approved = BigDecimal.ZERO;
        if (donationRequestRepository != null) {
            BigDecimal sum = donationRequestRepository.sumApprovedQuantityByDonationId(donation.getId());
            if (sum != null) {
                approved = sum;
            }
        }

        FoodDonationResponse response = FoodDonationResponse.fromEntity(donation, approved);
        if (response.getRemainingQuantity() == null || response.getRemainingQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new FoodDonationNotFoundException(donationId);
        }
        return response;
    }

    private Organisation resolveAuthenticatedVerifiedNgoOrganisation() {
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
            throw new AccessDeniedException("PLATFORM_ADMIN accounts cannot access NGO donation discovery");
        }

        UUID organisationId = userDetails.getOrganizationId();
        if (organisationId == null) {
            throw new AccessDeniedException("Authenticated user is not associated with an organisation");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        if (organisation.getType() != OrganisationType.NGO) {
            throw new AccessDeniedException("Only NGO organisations can access donation discovery");
        }

        organisationVerificationService.validateOrganisationCanParticipate(organisation.getId());
        return organisation;
    }

    private String resolveSortField(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return DEFAULT_SORT_BY;
        }
        String trimmed = sortBy.trim();
        if (!ALLOWED_SORT_FIELDS.contains(trimmed)) {
            throw new IllegalArgumentException(
                    "Invalid sort field '" + trimmed + "'. Allowed values: createdAt, availableUntil, quantity"
            );
        }
        return trimmed;
    }

    private Sort.Direction resolveSortDirection(String sortDirection) {
        if (sortDirection == null || sortDirection.isBlank()) {
            return Sort.Direction.ASC;
        }
        return Sort.Direction.fromOptionalString(sortDirection.trim())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid sort direction '" + sortDirection + "'. Allowed values: ASC, DESC"
                ));
    }

    private String buildKeywordPattern(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.length() > MAX_KEYWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "Search keyword cannot exceed " + MAX_KEYWORD_LENGTH + " characters"
            );
        }
        String escaped = trimmed.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
