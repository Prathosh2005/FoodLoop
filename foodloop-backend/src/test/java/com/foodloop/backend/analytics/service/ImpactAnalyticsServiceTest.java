package com.foodloop.backend.analytics.service;

import com.foodloop.backend.analytics.dto.CategoryBreakdownResponse;
import com.foodloop.backend.analytics.dto.ImpactOverviewResponse;
import com.foodloop.backend.analytics.dto.ImpactTrendsResponse;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.CategoryUnitProjection;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.DailyTrendProjection;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.OverviewCountsProjection;
import com.foodloop.backend.analytics.repository.ImpactAnalyticsRepository.UnitQuantityProjection;
import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import java.time.LocalDate;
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
class ImpactAnalyticsServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-09T11:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDate FIXED_DATE = LocalDate.now(FIXED_CLOCK);

    @Mock
    private ImpactAnalyticsRepository impactAnalyticsRepository;
    @Mock
    private OrganisationRepository organisationRepository;
    @Mock
    private UserRepository userRepository;

    private ImpactAnalyticsService impactAnalyticsService;
    private Organisation verifiedProvider;
    private Organisation verifiedNgo;
    private User providerUser;
    private User ngoUser;

    @BeforeEach
    void setUp() {
        OrganisationVerificationService verificationService = new OrganisationVerificationService(organisationRepository);
        impactAnalyticsService = new ImpactAnalyticsService(
                impactAnalyticsRepository,
                organisationRepository,
                userRepository,
                verificationService,
                FIXED_CLOCK
        );

        verifiedProvider = createOrg("City Bakery", OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED);
        verifiedNgo = createOrg("Helping Hands", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED);
        providerUser = createUser(verifiedProvider, "prov@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        ngoUser = createUser(verifiedNgo, "ngo@hands.org", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Organisation createOrg(String name, OrganisationType type, OrganisationVerificationStatus status) {
        Organisation org = new Organisation(
                name, type, "Desc", name.toLowerCase().replace(" ", "") + "@ex.com",
                "1234567890", "REG-" + UUID.randomUUID().toString().substring(0, 6), "12 St", status
        );
        ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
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

    private OverviewCountsProjection overviewCounts(long collections, long partners, long donations) {
        return new OverviewCountsProjection() {
            @Override
            public long getTotalVerifiedCollections() {
                return collections;
            }

            @Override
            public long getDistinctPartnerOrganisations() {
                return partners;
            }

            @Override
            public long getDistinctDonationsContributed() {
                return donations;
            }
        };
    }

    private UnitQuantityProjection unitProj(QuantityUnit unit, long count, String qty) {
        return new UnitQuantityProjection() {
            @Override
            public QuantityUnit getQuantityUnit() {
                return unit;
            }

            @Override
            public long getVerifiedCollectionCount() {
                return count;
            }

            @Override
            public BigDecimal getRecordedCollectedQuantity() {
                return new BigDecimal(qty);
            }
        };
    }

    @Test
    @DisplayName("Overview separates incompatible units without summing and handles empty or single-unit orgs")
    void overviewHandlesSingleMultiAndEmptyUnitsCorrectly() {
        // Multi-unit Provider: KG + BOX must remain separated
        authenticateAs(providerUser);
        when(userRepository.findById(providerUser.getId())).thenReturn(Optional.of(providerUser));
        when(organisationRepository.findById(verifiedProvider.getId())).thenReturn(Optional.of(verifiedProvider));
        when(impactAnalyticsRepository.findProviderOverviewCounts(verifiedProvider.getId()))
                .thenReturn(overviewCounts(3L, 2L, 2L));
        when(impactAnalyticsRepository.findProviderUnitTotals(verifiedProvider.getId()))
                .thenReturn(List.of(unitProj(QuantityUnit.BOX, 1L, "5.00"), unitProj(QuantityUnit.KG, 2L, "15.00")));

        ImpactOverviewResponse multiOverview = impactAnalyticsService.getMyOverview();
        assertEquals(3L, multiOverview.getTotalVerifiedCollections());
        assertEquals(2L, multiOverview.getDistinctPartnerOrganisations());
        assertEquals(2L, multiOverview.getDistinctDonationsContributed());
        assertEquals(2, multiOverview.getTotalsByUnit().size());
        assertNull(multiOverview.getRecordedCollectedQuantity(), "Incompatible units must never be summed");
        assertNull(multiOverview.getQuantityUnit());
        assertEquals(ImpactAnalyticsService.QUANTITY_SEMANTICS, multiOverview.getQuantitySemantics());

        // Single-unit NGO populates scalar total & unit cleanly
        authenticateAs(ngoUser);
        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(ngoUser));
        when(organisationRepository.findById(verifiedNgo.getId())).thenReturn(Optional.of(verifiedNgo));
        when(impactAnalyticsRepository.findNgoOverviewCounts(verifiedNgo.getId()))
                .thenReturn(overviewCounts(2L, 1L, 2L));
        when(impactAnalyticsRepository.findNgoUnitTotals(verifiedNgo.getId()))
                .thenReturn(List.of(unitProj(QuantityUnit.KG, 2L, "12.50")));

        ImpactOverviewResponse singleOverview = impactAnalyticsService.getMyOverview();
        assertEquals(new BigDecimal("12.50"), singleOverview.getRecordedCollectedQuantity());
        assertEquals(QuantityUnit.KG, singleOverview.getQuantityUnit());

        // Empty NGO returns zeroes and empty list
        when(impactAnalyticsRepository.findNgoOverviewCounts(verifiedNgo.getId()))
                .thenReturn(overviewCounts(0L, 0L, 0L));
        when(impactAnalyticsRepository.findNgoUnitTotals(verifiedNgo.getId())).thenReturn(List.of());
        ImpactOverviewResponse emptyOverview = impactAnalyticsService.getMyOverview();
        assertEquals(0L, emptyOverview.getTotalVerifiedCollections());
        assertEquals(BigDecimal.ZERO, emptyOverview.getRecordedCollectedQuantity());
        assertTrue(emptyOverview.getTotalsByUnit().isEmpty());
    }

    @Test
    @DisplayName("Category breakdown groups by category and unit accurately")
    void categoryBreakdownGroupsByCategoryAndUnit() {
        authenticateAs(providerUser);
        when(userRepository.findById(providerUser.getId())).thenReturn(Optional.of(providerUser));
        when(organisationRepository.findById(verifiedProvider.getId())).thenReturn(Optional.of(verifiedProvider));

        CategoryUnitProjection item1 = new CategoryUnitProjection() {
            @Override
            public FoodCategory getFoodCategory() {
                return FoodCategory.BAKERY;
            }

            @Override
            public QuantityUnit getQuantityUnit() {
                return QuantityUnit.KG;
            }

            @Override
            public long getVerifiedCollectionCount() {
                return 2L;
            }

            @Override
            public BigDecimal getRecordedCollectedQuantity() {
                return new BigDecimal("18.00");
            }
        };
        when(impactAnalyticsRepository.findProviderCategoryBreakdown(verifiedProvider.getId()))
                .thenReturn(List.of(item1));

        CategoryBreakdownResponse breakdown = impactAnalyticsService.getMyCategoryBreakdown();
        assertEquals(2L, breakdown.getTotalVerifiedCollections());
        assertEquals(1, breakdown.getCategories().size());
        assertEquals(FoodCategory.BAKERY, breakdown.getCategories().get(0).getFoodCategory());
        assertEquals(QuantityUnit.KG, breakdown.getCategories().get(0).getQuantityUnit());
    }

    @Test
    @DisplayName("Trends validate date ranges, reject from > to and > 365 days, and exclude future dates")
    void trendsValidateRangesAndExcludeFutureDates() {
        authenticateAs(ngoUser);
        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(ngoUser));
        when(organisationRepository.findById(verifiedNgo.getId())).thenReturn(Optional.of(verifiedNgo));

        // Invalid ranges
        assertThrows(IllegalArgumentException.class,
                () -> impactAnalyticsService.getMyTrends(FIXED_DATE, FIXED_DATE.minusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> impactAnalyticsService.getMyTrends(FIXED_DATE.minusDays(365), FIXED_DATE));

        // Pure future window clamps `to` to today and returns empty without hitting aggregate query
        ImpactTrendsResponse futureTrends = impactAnalyticsService.getMyTrends(
                FIXED_DATE.plusDays(1), FIXED_DATE.plusDays(5)
        );
        assertEquals(FIXED_DATE, futureTrends.getTo());
        assertEquals(0L, futureTrends.getTotalVerifiedCollections());
        assertTrue(futureTrends.getTrends().isEmpty());
        verify(impactAnalyticsRepository, never()).findNgoDailyTrends(any(), any(), any());

        // Overlapping window uses exclusive end boundary effectiveTo.plusDays(1).atStartOfDay()
        DailyTrendProjection row = new DailyTrendProjection() {
            @Override
            public int getYear() {
                return FIXED_DATE.getYear();
            }

            @Override
            public int getMonth() {
                return FIXED_DATE.getMonthValue();
            }

            @Override
            public int getDay() {
                return FIXED_DATE.getDayOfMonth();
            }

            @Override
            public QuantityUnit getQuantityUnit() {
                return QuantityUnit.KG;
            }

            @Override
            public long getVerifiedCollectionCount() {
                return 1L;
            }

            @Override
            public BigDecimal getRecordedCollectedQuantity() {
                return new BigDecimal("10.00");
            }
        };
        when(impactAnalyticsRepository.findNgoDailyTrends(
                eq(verifiedNgo.getId()),
                eq(FIXED_DATE.minusDays(5).atStartOfDay()),
                eq(FIXED_DATE.plusDays(1).atStartOfDay())
        )).thenReturn(List.of(row));

        ImpactTrendsResponse validTrends = impactAnalyticsService.getMyTrends(
                FIXED_DATE.minusDays(5), FIXED_DATE.plusDays(3)
        );
        assertEquals(FIXED_DATE, validTrends.getTo());
        assertEquals(1, validTrends.getTrends().size());
        assertEquals(FIXED_DATE, validTrends.getTrends().get(0).getDate());

        // Past empty range queries [from 00:00, to+1 00:00) and returns empty safely
        LocalDate pastDay = FIXED_DATE.minusDays(10);
        when(impactAnalyticsRepository.findNgoDailyTrends(
                eq(verifiedNgo.getId()),
                eq(pastDay.atStartOfDay()),
                eq(pastDay.plusDays(1).atStartOfDay())
        )).thenReturn(List.of());
        ImpactTrendsResponse emptyPastTrends = impactAnalyticsService.getMyTrends(pastDay, pastDay);
        assertEquals(pastDay, emptyPastTrends.getFrom());
        assertEquals(pastDay, emptyPastTrends.getTo());
        assertEquals(0L, emptyPastTrends.getTotalVerifiedCollections());
        assertTrue(emptyPastTrends.getTrends().isEmpty());
    }

    @Test
    @DisplayName("Rejects PLATFORM_ADMIN, org-less, unverified org, locked, and inactive users")
    void enforcesSecurityAndVerificationChecks() {
        User admin = createUser(null, "admin@foodloop.org", UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE);
        authenticateAs(admin);
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
        assertThrows(AccessDeniedException.class, () -> impactAnalyticsService.getMyOverview());

        User orgless = createUser(null, "noorg@foodloop.org", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        CustomUserDetails orglessDetails = new CustomUserDetails(
                orgless.getId(), orgless.getEmail(), "hash", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                null, null, null, Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(orglessDetails, null, orglessDetails.getAuthorities())
        );
        when(userRepository.findById(orgless.getId())).thenReturn(Optional.of(orgless));
        assertThrows(AccessDeniedException.class, () -> impactAnalyticsService.getMyOverview());

        Organisation suspendedOrg = createOrg("Suspended", OrganisationType.PROVIDER, OrganisationVerificationStatus.SUSPENDED);
        User suspUser = createUser(suspendedOrg, "susp@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        authenticateAs(suspUser);
        when(userRepository.findById(suspUser.getId())).thenReturn(Optional.of(suspUser));
        when(organisationRepository.findById(suspendedOrg.getId())).thenReturn(Optional.of(suspendedOrg));
        assertThrows(AccessDeniedException.class, () -> impactAnalyticsService.getMyCategoryBreakdown());

        User lockedUser = createUser(verifiedProvider, "locked@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        authenticateAs(lockedUser);
        User lockedInDb = createUser(verifiedProvider, "locked@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED);
        ReflectionTestUtils.setField(lockedInDb, "id", lockedUser.getId());
        when(userRepository.findById(lockedUser.getId())).thenReturn(Optional.of(lockedInDb));
        assertThrows(LockedException.class, () -> impactAnalyticsService.getMyTrends(null, null));

        User inactiveInDb = createUser(verifiedProvider, "locked@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE);
        ReflectionTestUtils.setField(inactiveInDb, "id", lockedUser.getId());
        when(userRepository.findById(lockedUser.getId())).thenReturn(Optional.of(inactiveInDb));
        assertThrows(DisabledException.class, () -> impactAnalyticsService.getMyTrends(null, null));
    }
}
