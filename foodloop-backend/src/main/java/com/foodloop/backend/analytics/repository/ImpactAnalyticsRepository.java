package com.foodloop.backend.analytics.repository;

import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.verification.entity.CollectionVerification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Read-only aggregate repository computing organisation-scoped impact analytics
 * exclusively from verified, completed QR collection records.
 */
@org.springframework.stereotype.Repository
public interface ImpactAnalyticsRepository extends Repository<CollectionVerification, UUID> {

    interface OverviewCountsProjection {
        long getTotalVerifiedCollections();

        long getDistinctPartnerOrganisations();

        long getDistinctDonationsContributed();
    }

    interface UnitQuantityProjection {
        QuantityUnit getQuantityUnit();

        long getVerifiedCollectionCount();

        BigDecimal getRecordedCollectedQuantity();
    }

    interface CategoryUnitProjection {
        FoodCategory getFoodCategory();

        QuantityUnit getQuantityUnit();

        long getVerifiedCollectionCount();

        BigDecimal getRecordedCollectedQuantity();
    }

    interface DailyTrendProjection {
        int getYear();

        int getMonth();

        int getDay();

        QuantityUnit getQuantityUnit();

        long getVerifiedCollectionCount();

        BigDecimal getRecordedCollectedQuantity();
    }

    @Query("SELECT COUNT(DISTINCT cv.id) AS totalVerifiedCollections, " +
           "COUNT(DISTINCT r.ngoOrganisation.id) AS distinctPartnerOrganisations, " +
           "COUNT(DISTINCT d.id) AS distinctDonationsContributed " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.providerOrganisation.id = :organisationId " +
           "AND d.providerOrganisation.id = :organisationId")
    OverviewCountsProjection findProviderOverviewCounts(@Param("organisationId") UUID organisationId);

    @Query("SELECT COUNT(DISTINCT cv.id) AS totalVerifiedCollections, " +
           "COUNT(DISTINCT d.providerOrganisation.id) AS distinctPartnerOrganisations, " +
           "COUNT(DISTINCT d.id) AS distinctDonationsContributed " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.ngoOrganisation.id = :organisationId " +
           "AND r.ngoOrganisation.id = :organisationId")
    OverviewCountsProjection findNgoOverviewCounts(@Param("organisationId") UUID organisationId);

    @Query("SELECT r.quantityUnit AS quantityUnit, " +
           "COUNT(DISTINCT cv.id) AS verifiedCollectionCount, " +
           "COALESCE(SUM(r.requestedQuantity), 0) AS recordedCollectedQuantity " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.providerOrganisation.id = :organisationId " +
           "AND d.providerOrganisation.id = :organisationId " +
           "GROUP BY r.quantityUnit " +
           "ORDER BY r.quantityUnit ASC")
    List<UnitQuantityProjection> findProviderUnitTotals(@Param("organisationId") UUID organisationId);

    @Query("SELECT r.quantityUnit AS quantityUnit, " +
           "COUNT(DISTINCT cv.id) AS verifiedCollectionCount, " +
           "COALESCE(SUM(r.requestedQuantity), 0) AS recordedCollectedQuantity " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.ngoOrganisation.id = :organisationId " +
           "AND r.ngoOrganisation.id = :organisationId " +
           "GROUP BY r.quantityUnit " +
           "ORDER BY r.quantityUnit ASC")
    List<UnitQuantityProjection> findNgoUnitTotals(@Param("organisationId") UUID organisationId);

    @Query("SELECT d.foodCategory AS foodCategory, " +
           "r.quantityUnit AS quantityUnit, " +
           "COUNT(DISTINCT cv.id) AS verifiedCollectionCount, " +
           "COALESCE(SUM(r.requestedQuantity), 0) AS recordedCollectedQuantity " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.providerOrganisation.id = :organisationId " +
           "AND d.providerOrganisation.id = :organisationId " +
           "GROUP BY d.foodCategory, r.quantityUnit " +
           "ORDER BY d.foodCategory ASC, r.quantityUnit ASC")
    List<CategoryUnitProjection> findProviderCategoryBreakdown(@Param("organisationId") UUID organisationId);

    @Query("SELECT d.foodCategory AS foodCategory, " +
           "r.quantityUnit AS quantityUnit, " +
           "COUNT(DISTINCT cv.id) AS verifiedCollectionCount, " +
           "COALESCE(SUM(r.requestedQuantity), 0) AS recordedCollectedQuantity " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.ngoOrganisation.id = :organisationId " +
           "AND r.ngoOrganisation.id = :organisationId " +
           "GROUP BY d.foodCategory, r.quantityUnit " +
           "ORDER BY d.foodCategory ASC, r.quantityUnit ASC")
    List<CategoryUnitProjection> findNgoCategoryBreakdown(@Param("organisationId") UUID organisationId);

    @Query("SELECT YEAR(cv.verifiedAt) AS year, " +
           "MONTH(cv.verifiedAt) AS month, " +
           "DAY(cv.verifiedAt) AS day, " +
           "r.quantityUnit AS quantityUnit, " +
           "COUNT(DISTINCT cv.id) AS verifiedCollectionCount, " +
           "COALESCE(SUM(r.requestedQuantity), 0) AS recordedCollectedQuantity " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.providerOrganisation.id = :organisationId " +
           "AND d.providerOrganisation.id = :organisationId " +
           "AND cv.verifiedAt >= :startInclusive " +
           "AND cv.verifiedAt < :endExclusive " +
           "GROUP BY YEAR(cv.verifiedAt), MONTH(cv.verifiedAt), DAY(cv.verifiedAt), r.quantityUnit " +
           "ORDER BY YEAR(cv.verifiedAt) ASC, MONTH(cv.verifiedAt) ASC, DAY(cv.verifiedAt) ASC, r.quantityUnit ASC")
    List<DailyTrendProjection> findProviderDailyTrends(
            @Param("organisationId") UUID organisationId,
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive
    );

    @Query("SELECT YEAR(cv.verifiedAt) AS year, " +
           "MONTH(cv.verifiedAt) AS month, " +
           "DAY(cv.verifiedAt) AS day, " +
           "r.quantityUnit AS quantityUnit, " +
           "COUNT(DISTINCT cv.id) AS verifiedCollectionCount, " +
           "COALESCE(SUM(r.requestedQuantity), 0) AS recordedCollectedQuantity " +
           "FROM CollectionVerification cv " +
           "JOIN cv.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE p.status = com.foodloop.backend.pickup.entity.PickupStatus.COMPLETED " +
           "AND cv.tokenConsumed = true " +
           "AND p.actualCollectedAt IS NOT NULL " +
           "AND cv.ngoOrganisation.id = :organisationId " +
           "AND r.ngoOrganisation.id = :organisationId " +
           "AND cv.verifiedAt >= :startInclusive " +
           "AND cv.verifiedAt < :endExclusive " +
           "GROUP BY YEAR(cv.verifiedAt), MONTH(cv.verifiedAt), DAY(cv.verifiedAt), r.quantityUnit " +
           "ORDER BY YEAR(cv.verifiedAt) ASC, MONTH(cv.verifiedAt) ASC, DAY(cv.verifiedAt) ASC, r.quantityUnit ASC")
    List<DailyTrendProjection> findNgoDailyTrends(
            @Param("organisationId") UUID organisationId,
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive
    );
}
