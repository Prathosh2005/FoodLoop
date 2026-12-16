package com.foodloop.backend.request.repository;

import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access repository for {@link DonationRequest} entities.
 */
@Repository
public interface DonationRequestRepository extends JpaRepository<DonationRequest, UUID> {

    /**
     * Checks whether the given NGO already has an active request (e.g., PENDING or APPROVED)
     * for the specified food donation.
     *
     * @param foodDonationId    ID of the food donation
     * @param ngoOrganisationId ID of the NGO organisation
     * @param statuses          collection of active statuses
     * @return true if an active request already exists
     */
    boolean existsByFoodDonationIdAndNgoOrganisationIdAndStatusIn(
            UUID foodDonationId,
            UUID ngoOrganisationId,
            Collection<DonationRequestStatus> statuses
    );

    /**
     * Projection mapping a donation ID to its total APPROVED request quantity.
     */
    interface DonationApprovedQuantityProjection {
        UUID getFoodDonationId();

        BigDecimal getApprovedQuantity();
    }

    /**
     * Calculates the total approved quantity reserved for a food donation.
     * PENDING, REJECTED, and CANCELLED requests are excluded.
     *
     * @param donationId ID of the food donation
     * @return sum of APPROVED requested quantities (0 if none)
     */
    @Query("SELECT COALESCE(SUM(r.requestedQuantity), 0) FROM DonationRequest r " +
           "WHERE r.foodDonation.id = :donationId " +
           "AND r.status = com.foodloop.backend.request.entity.DonationRequestStatus.APPROVED")
    BigDecimal sumApprovedQuantityByDonationId(@Param("donationId") UUID donationId);

    /**
     * Batch-calculates total APPROVED request quantities across a set of donations to avoid N+1 queries.
     *
     * @param donationIds donation identifiers
     * @return aggregate projections for donations having at least one APPROVED request
     */
    @Query("SELECT r.foodDonation.id AS foodDonationId, COALESCE(SUM(r.requestedQuantity), 0) AS approvedQuantity " +
           "FROM DonationRequest r " +
           "WHERE r.foodDonation.id IN :donationIds " +
           "AND r.status = com.foodloop.backend.request.entity.DonationRequestStatus.APPROVED " +
           "GROUP BY r.foodDonation.id")
    List<DonationApprovedQuantityProjection> sumApprovedQuantitiesByDonationIds(
            @Param("donationIds") Collection<UUID> donationIds
    );

    /**
     * Locks all matching requests belonging to a donation in deterministic ID order after acquiring
     * the parent FoodDonation lock, preserving canonical lock order (FoodDonation -> DonationRequest).
     *
     * @param donationId parent food donation ID
     * @param statuses   request statuses to lock
     * @return locked requests ordered by ID ascending
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM DonationRequest r " +
           "WHERE r.foodDonation.id = :donationId " +
           "AND r.status IN :statuses " +
           "ORDER BY r.id ASC")
    List<DonationRequest> findByFoodDonationIdAndStatusInForUpdate(
            @Param("donationId") UUID donationId,
            @Param("statuses") Collection<DonationRequestStatus> statuses
    );

    /**
     * Retrieve paginated requests submitted by a specific NGO organisation.
     */
    @EntityGraph(attributePaths = {"foodDonation", "foodDonation.providerOrganisation", "ngoOrganisation"})
    Page<DonationRequest> findByNgoOrganisationId(UUID ngoOrganisationId, Pageable pageable);

    /**
     * Retrieve paginated requests submitted by a specific NGO organisation filtered by status.
     */
    @EntityGraph(attributePaths = {"foodDonation", "foodDonation.providerOrganisation", "ngoOrganisation"})
    Page<DonationRequest> findByNgoOrganisationIdAndStatus(
            UUID ngoOrganisationId,
            DonationRequestStatus status,
            Pageable pageable
    );

    /**
     * Retrieve a single request owned by the specified NGO organisation with eager associations
     * to avoid N+1 queries.
     */
    @Query("SELECT r FROM DonationRequest r " +
           "JOIN FETCH r.foodDonation d " +
           "JOIN FETCH d.providerOrganisation " +
           "JOIN FETCH r.ngoOrganisation ngo " +
           "WHERE r.id = :requestId " +
           "AND ngo.id = :ngoOrganisationId")
    Optional<DonationRequest> findByIdAndNgoOrganisationIdWithDetails(
            @Param("requestId") UUID requestId,
            @Param("ngoOrganisationId") UUID ngoOrganisationId
    );

    /**
     * Retrieve paginated incoming requests for a specific food donation.
     */
    @EntityGraph(attributePaths = {"foodDonation", "foodDonation.providerOrganisation", "ngoOrganisation"})
    Page<DonationRequest> findByFoodDonationId(UUID foodDonationId, Pageable pageable);

    /**
     * Retrieve paginated incoming requests for a specific food donation filtered by status.
     */
    @EntityGraph(attributePaths = {"foodDonation", "foodDonation.providerOrganisation", "ngoOrganisation"})
    Page<DonationRequest> findByFoodDonationIdAndStatus(
            UUID foodDonationId,
            DonationRequestStatus status,
            Pageable pageable
    );

    /**
     * Retrieve a single request by ID with donation, provider organisation, and NGO organisation fetched.
     */
    @Query("SELECT r FROM DonationRequest r " +
           "JOIN FETCH r.foodDonation d " +
           "JOIN FETCH d.providerOrganisation " +
           "JOIN FETCH r.ngoOrganisation " +
           "WHERE r.id = :requestId")
    Optional<DonationRequest> findByIdWithDetails(@Param("requestId") UUID requestId);

    /**
     * Load a DonationRequest row with a PostgreSQL PESSIMISTIC_WRITE lock to serialize
     * concurrent pickup creation attempts against the same request.
     *
     * @param requestId ID of the donation request
     * @return Optional containing the locked DonationRequest
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM DonationRequest r WHERE r.id = :requestId")
    Optional<DonationRequest> findByIdForUpdate(@Param("requestId") UUID requestId);

    /**
     * Retrieve only the parent food donation ID for a donation request without hydrating
     * JPA entities into the persistence context before acquiring pessimistic locks.
     *
     * @param requestId ID of the donation request
     * @return Optional containing the parent food donation ID
     */
    @Query("SELECT r.foodDonation.id FROM DonationRequest r WHERE r.id = :requestId")
    Optional<UUID> findFoodDonationIdById(@Param("requestId") UUID requestId);
}
