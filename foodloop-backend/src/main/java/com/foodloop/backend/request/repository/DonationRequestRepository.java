package com.foodloop.backend.request.repository;

import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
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
}
