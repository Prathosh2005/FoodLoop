package com.foodloop.backend.organization.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.notification.service.NotificationService;
import com.foodloop.backend.organization.dto.AdminOrganisationDecisionNoteRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationDetailResponse;
import com.foodloop.backend.organization.dto.AdminOrganisationReasonRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationSummaryResponse;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.repository.OrganisationSpecifications;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Service handling PLATFORM_ADMIN review, approval, and rejection of FoodLoop organisations.
 * Always revalidates the authenticated admin against PostgreSQL before performing operations.
 */
@Service
public class AdminOrganisationService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_KEYWORD_LENGTH = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "updatedAt", "name");

    private final OrganisationRepository organisationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    @Autowired
    public AdminOrganisationService(
            OrganisationRepository organisationRepository,
            UserRepository userRepository,
            NotificationService notificationService,
            Clock clock
    ) {
        this.organisationRepository = organisationRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /**
     * Lists organisations for PLATFORM_ADMIN review with optional status, type, and keyword filters.
     */
    @Transactional(readOnly = true)
    public PagedResponse<AdminOrganisationSummaryResponse> listOrganisations(
            OrganisationVerificationStatus status,
            OrganisationType type,
            String keyword,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {
        resolveAuthenticatedPlatformAdmin();

        String normalizedKeywordPattern = normalizeKeywordPattern(keyword);
        Pageable pageable = createPageable(page, size, sortBy, sortDir);

        Specification<Organisation> spec = OrganisationSpecifications.withAdminFilters(
                status,
                type,
                normalizedKeywordPattern
        );
        Page<Organisation> resultPage = organisationRepository.findAll(spec, pageable);
        return PagedResponse.fromPage(resultPage.map(AdminOrganisationSummaryResponse::fromEntity));
    }

    /**
     * Retrieves detailed administrative view of a single organisation by ID.
     */
    @Transactional(readOnly = true)
    public AdminOrganisationDetailResponse getOrganisationDetail(UUID organisationId) {
        resolveAuthenticatedPlatformAdmin();
        if (organisationId == null) {
            throw new IllegalArgumentException("Organisation ID cannot be null");
        }
        Organisation organisation = organisationRepository.findByIdWithReviewer(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));
        return AdminOrganisationDetailResponse.fromEntity(organisation);
    }

    /**
     * Approves a PENDING organisation (PENDING -> VERIFIED) inside a single transaction with notifications.
     */
    @Transactional
    public AdminOrganisationDetailResponse approveOrganisation(
            UUID organisationId,
            AdminOrganisationDecisionNoteRequest request
    ) {
        User admin = resolveAuthenticatedPlatformAdmin();
        if (organisationId == null) {
            throw new IllegalArgumentException("Organisation ID cannot be null");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        String reviewNote = request != null ? request.getReviewNote() : null;
        organisation.applyVerificationDecision(
                OrganisationVerificationStatus.VERIFIED,
                admin,
                reviewNote,
                LocalDateTime.now(clock)
        );

        Organisation saved = organisationRepository.saveAndFlush(organisation);
        if (notificationService != null) {
            notificationService.notifyOrganisationVerified(saved);
        }
        return AdminOrganisationDetailResponse.fromEntity(saved);
    }

    /**
     * Rejects a PENDING organisation (PENDING -> REJECTED) with a mandatory reason inside a single transaction.
     */
    @Transactional
    public AdminOrganisationDetailResponse rejectOrganisation(
            UUID organisationId,
            AdminOrganisationReasonRequest request
    ) {
        User admin = resolveAuthenticatedPlatformAdmin();
        if (organisationId == null) {
            throw new IllegalArgumentException("Organisation ID cannot be null");
        }
        if (request == null) {
            throw new IllegalArgumentException("Rejection reason payload is required");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        organisation.applyVerificationDecision(
                OrganisationVerificationStatus.REJECTED,
                admin,
                request.getReason(),
                LocalDateTime.now(clock)
        );

        Organisation saved = organisationRepository.saveAndFlush(organisation);
        if (notificationService != null) {
            notificationService.notifyOrganisationRejected(saved);
        }
        return AdminOrganisationDetailResponse.fromEntity(saved);
    }

    private User resolveAuthenticatedPlatformAdmin() {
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

        if (user.getRole() != UserRole.PLATFORM_ADMIN || user.getOrganization() != null) {
            throw new AccessDeniedException("Only active PLATFORM_ADMIN accounts may perform administrative actions");
        }

        return user;
    }

    private String normalizeKeywordPattern(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_KEYWORD_LENGTH) {
            throw new IllegalArgumentException("Keyword cannot exceed " + MAX_KEYWORD_LENGTH + " characters");
        }
        String escaped = trimmed.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private Pageable createPageable(int page, int size, String sortBy, String sortDir) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }

        String normalizedSortBy = (sortBy == null || sortBy.isBlank()) ? "createdAt" : sortBy.trim();
        if (!ALLOWED_SORT_FIELDS.contains(normalizedSortBy)) {
            throw new IllegalArgumentException("Unsupported sort field: " + normalizedSortBy);
        }

        String normalizedSortDir = (sortDir == null || sortDir.isBlank()) ? "DESC" : sortDir.trim().toUpperCase(Locale.ROOT);
        Sort.Direction direction;
        if ("ASC".equals(normalizedSortDir)) {
            direction = Sort.Direction.ASC;
        } else if ("DESC".equals(normalizedSortDir)) {
            direction = Sort.Direction.DESC;
        } else {
            throw new IllegalArgumentException("Unsupported sort direction: " + sortDir);
        }

        return PageRequest.of(page, size, Sort.by(direction, normalizedSortBy));
    }
}
