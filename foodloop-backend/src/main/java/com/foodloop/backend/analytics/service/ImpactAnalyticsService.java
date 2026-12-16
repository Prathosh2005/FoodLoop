package com.foodloop.backend.analytics.service;

import com.foodloop.backend.analytics.dto.CategoryBreakdownResponse;
import com.foodloop.backend.analytics.dto.CategoryImpactItem;
import com.foodloop.backend.analytics.dto.ImpactOverviewResponse;
import com.foodloop.backend.analytics.dto.ImpactTrendsResponse;
import com.foodloop.backend.analytics.dto.TrendDataPoint;
import com.foodloop.backend.analytics.dto.UnitQuantitySummary;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.CategoryUnitProjection;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.DailyTrendProjection;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.OverviewCountsProjection;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.UnitQuantityProjection;
import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Service providing read-only, organisation-scoped food rescue impact analytics
 * derived strictly from QR-verified completed collections.
 * Incompatible {@link QuantityUnit} values are never summed together.
 */
@Service
public class ImpactAnalyticsService {

    public static final String QUANTITY_SEMANTICS = "RECORDED_COLLECTED_QUANTITY";
    public static final int DEFAULT_TREND_WINDOW_DAYS = 30;
    public static final int MAX_TREND_RANGE_DAYS = 365;

    private final ImpactAnalyticsRepository impactAnalyticsRepository;
    private final OrganisationRepository organisationRepository;
    private final UserRepository userRepository;
    private final OrganisationVerificationService organisationVerificationService;
    private final Clock clock;

    public ImpactAnalyticsService(
            ImpactAnalyticsRepository impactAnalyticsRepository,
            OrganisationRepository organisationRepository,
            UserRepository userRepository,
            OrganisationVerificationService organisationVerificationService
    ) {
        this(
                impactAnalyticsRepository,
                organisationRepository,
                userRepository,
                organisationVerificationService,
                Clock.systemDefaultZone()
        );
    }

    @Autowired
    public ImpactAnalyticsService(
            ImpactAnalyticsRepository impactAnalyticsRepository,
            OrganisationRepository organisationRepository,
            UserRepository userRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock
    ) {
        this.impactAnalyticsRepository = impactAnalyticsRepository;
        this.organisationRepository = organisationRepository;
        this.userRepository = userRepository;
        this.organisationVerificationService = organisationVerificationService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /**
     * Returns high-level verified collection impact metrics for the authenticated, verified organisation.
     */
    @Transactional(readOnly = true)
    public ImpactOverviewResponse getMyOverview() {
        Organisation organisation = resolveAuthenticatedVerifiedOrganisation();

        OverviewCountsProjection counts = organisation.getType() == OrganisationType.PROVIDER
                ? impactAnalyticsRepository.findProviderOverviewCounts(organisation.getId())
                : impactAnalyticsRepository.findNgoOverviewCounts(organisation.getId());

        List<UnitQuantityProjection> unitRows = organisation.getType() == OrganisationType.PROVIDER
                ? impactAnalyticsRepository.findProviderUnitTotals(organisation.getId())
                : impactAnalyticsRepository.findNgoUnitTotals(organisation.getId());

        List<UnitQuantitySummary> totalsByUnit = unitRows.stream()
                .map(row -> new UnitQuantitySummary(
                        row.getQuantityUnit(),
                        row.getVerifiedCollectionCount(),
                        row.getRecordedCollectedQuantity() != null ? row.getRecordedCollectedQuantity() : BigDecimal.ZERO
                ))
                .toList();

        long totalVerified = counts != null ? counts.getTotalVerifiedCollections() : 0L;
        long distinctPartners = counts != null ? counts.getDistinctPartnerOrganisations() : 0L;
        long distinctDonations = counts != null ? counts.getDistinctDonationsContributed() : 0L;

        BigDecimal singleTotalQuantity = null;
        QuantityUnit singleUnit = null;
        if (totalsByUnit.isEmpty()) {
            singleTotalQuantity = BigDecimal.ZERO;
        } else if (totalsByUnit.size() == 1) {
            singleTotalQuantity = totalsByUnit.get(0).getRecordedCollectedQuantity();
            singleUnit = totalsByUnit.get(0).getQuantityUnit();
        }

        return new ImpactOverviewResponse(
                organisation.getId(),
                organisation.getName(),
                organisation.getType(),
                QUANTITY_SEMANTICS,
                totalVerified,
                singleTotalQuantity,
                singleUnit,
                totalsByUnit,
                distinctPartners,
                distinctDonations
        );
    }

    /**
     * Returns verified collection counts and recorded collected quantities grouped by food category and unit.
     */
    @Transactional(readOnly = true)
    public CategoryBreakdownResponse getMyCategoryBreakdown() {
        Organisation organisation = resolveAuthenticatedVerifiedOrganisation();

        List<CategoryUnitProjection> rows = organisation.getType() == OrganisationType.PROVIDER
                ? impactAnalyticsRepository.findProviderCategoryBreakdown(organisation.getId())
                : impactAnalyticsRepository.findNgoCategoryBreakdown(organisation.getId());

        List<CategoryImpactItem> items = rows.stream()
                .map(row -> new CategoryImpactItem(
                        row.getFoodCategory(),
                        row.getQuantityUnit(),
                        row.getVerifiedCollectionCount(),
                        row.getRecordedCollectedQuantity() != null ? row.getRecordedCollectedQuantity() : BigDecimal.ZERO
                ))
                .toList();

        long totalVerified = items.stream().mapToLong(CategoryImpactItem::getVerifiedCollectionCount).sum();

        return new CategoryBreakdownResponse(
                organisation.getId(),
                organisation.getName(),
                organisation.getType(),
                QUANTITY_SEMANTICS,
                totalVerified,
                items
        );
    }

    /**
     * Returns daily verified collection trends within the validated date range (max 365 days, never future-dated).
     */
    @Transactional(readOnly = true)
    public ImpactTrendsResponse getMyTrends(LocalDate from, LocalDate to) {
        Organisation organisation = resolveAuthenticatedVerifiedOrganisation();

        LocalDate today = LocalDate.now(clock);

        LocalDate resolvedTo = to != null ? to : today;
        LocalDate resolvedFrom = from != null ? from : resolvedTo.minusDays(DEFAULT_TREND_WINDOW_DAYS - 1L);

        if (resolvedFrom.isAfter(resolvedTo)) {
            throw new IllegalArgumentException("'from' date cannot be after 'to' date");
        }

        long inclusiveDays = ChronoUnit.DAYS.between(resolvedFrom, resolvedTo) + 1L;
        if (inclusiveDays > MAX_TREND_RANGE_DAYS) {
            throw new IllegalArgumentException(
                    "Date range cannot exceed " + MAX_TREND_RANGE_DAYS + " days"
            );
        }

        LocalDate effectiveTo = resolvedTo.isAfter(today) ? today : resolvedTo;
        if (resolvedFrom.isAfter(today)) {
            return new ImpactTrendsResponse(
                    organisation.getId(),
                    organisation.getName(),
                    organisation.getType(),
                    resolvedFrom,
                    effectiveTo,
                    QUANTITY_SEMANTICS,
                    0L,
                    List.of()
            );
        }

        LocalDateTime startInclusive = resolvedFrom.atStartOfDay();
        LocalDateTime endExclusive = effectiveTo.plusDays(1L).atStartOfDay();

        List<DailyTrendProjection> rows = organisation.getType() == OrganisationType.PROVIDER
                ? impactAnalyticsRepository.findProviderDailyTrends(organisation.getId(), startInclusive, endExclusive)
                : impactAnalyticsRepository.findNgoDailyTrends(organisation.getId(), startInclusive, endExclusive);

        List<TrendDataPoint> points = rows.stream()
                .map(row -> new TrendDataPoint(
                        LocalDate.of(row.getYear(), row.getMonth(), row.getDay()),
                        row.getQuantityUnit(),
                        row.getVerifiedCollectionCount(),
                        row.getRecordedCollectedQuantity() != null ? row.getRecordedCollectedQuantity() : BigDecimal.ZERO
                ))
                .toList();

        long totalVerified = points.stream().mapToLong(TrendDataPoint::getVerifiedCollectionCount).sum();

        return new ImpactTrendsResponse(
                organisation.getId(),
                organisation.getName(),
                organisation.getType(),
                resolvedFrom,
                effectiveTo,
                QUANTITY_SEMANTICS,
                totalVerified,
                points
        );
    }

    private Organisation resolveAuthenticatedVerifiedOrganisation() {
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
            throw new AccessDeniedException("PLATFORM_ADMIN accounts cannot access organisation impact analytics");
        }

        UUID organisationId = user.getOrganization() != null ? user.getOrganization().getId() : null;
        if (organisationId == null) {
            throw new AccessDeniedException("Authenticated user is not associated with an organisation");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        if (organisation.getType() != OrganisationType.PROVIDER && organisation.getType() != OrganisationType.NGO) {
            throw new AccessDeniedException("Only PROVIDER or NGO organisations can access impact analytics");
        }

        organisationVerificationService.validateOrganisationCanParticipate(organisation.getId());
        return organisation;
    }
}
