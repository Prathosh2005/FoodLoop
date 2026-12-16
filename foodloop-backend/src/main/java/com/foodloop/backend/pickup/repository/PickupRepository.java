package com.foodloop.backend.pickup.repository;

import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access repository for {@link Pickup} entities.
 */
@Repository
public interface PickupRepository extends JpaRepository<Pickup, UUID> {

    /**
     * Retrieve a pickup by ID with its donation request, parent food donation,
     * provider organisation, and NGO organisation eagerly fetched to prevent N+1 queries.
     *
     * @param pickupId ID of the pickup
     * @return Optional containing the Pickup with full ownership associations
     */
    @Query("SELECT p FROM Pickup p " +
           "JOIN FETCH p.donationRequest r " +
           "JOIN FETCH r.foodDonation d " +
           "JOIN FETCH d.providerOrganisation " +
           "JOIN FETCH r.ngoOrganisation " +
           "WHERE p.id = :pickupId")
    Optional<Pickup> findByIdWithDetails(@Param("pickupId") UUID pickupId);

    /**
     * Retrieve paginated pickups scoped at database level to the requesting NGO organisation.
     */
    @EntityGraph(attributePaths = {
            "donationRequest",
            "donationRequest.foodDonation",
            "donationRequest.foodDonation.providerOrganisation",
            "donationRequest.ngoOrganisation"
    })
    Page<Pickup> findByDonationRequestNgoOrganisationId(UUID ngoOrganisationId, Pageable pageable);

    /**
     * Retrieve paginated pickups scoped at database level to the requesting NGO organisation
     * and filtered by pickup status.
     */
    @EntityGraph(attributePaths = {
            "donationRequest",
            "donationRequest.foodDonation",
            "donationRequest.foodDonation.providerOrganisation",
            "donationRequest.ngoOrganisation"
    })
    Page<Pickup> findByDonationRequestNgoOrganisationIdAndStatus(
            UUID ngoOrganisationId,
            PickupStatus status,
            Pageable pageable
    );

    /**
     * Retrieve paginated pickups scoped at database level to the owning provider organisation.
     */
    @EntityGraph(attributePaths = {
            "donationRequest",
            "donationRequest.foodDonation",
            "donationRequest.foodDonation.providerOrganisation",
            "donationRequest.ngoOrganisation"
    })
    Page<Pickup> findByDonationRequestFoodDonationProviderOrganisationId(
            UUID providerOrganisationId,
            Pageable pageable
    );

    /**
     * Retrieve paginated pickups scoped at database level to the owning provider organisation
     * and filtered by pickup status.
     */
    @EntityGraph(attributePaths = {
            "donationRequest",
            "donationRequest.foodDonation",
            "donationRequest.foodDonation.providerOrganisation",
            "donationRequest.ngoOrganisation"
    })
    Page<Pickup> findByDonationRequestFoodDonationProviderOrganisationIdAndStatus(
            UUID providerOrganisationId,
            PickupStatus status,
            Pageable pageable
    );

    /**
     * Check whether a donation request already has a pickup in any of the supplied statuses.
     */
    boolean existsByDonationRequestIdAndStatusIn(UUID donationRequestId, Collection<PickupStatus> statuses);

    /**
     * Check whether a food donation already has an associated pickup in any of the supplied statuses.
     */
    boolean existsByDonationRequestFoodDonationIdAndStatusIn(UUID foodDonationId, Collection<PickupStatus> statuses);

    /**
     * Load a Pickup row with a PostgreSQL PESSIMISTIC_WRITE lock inside canonical
     * FoodDonation -> DonationRequest -> Pickup lock ordering.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pickup p WHERE p.id = :pickupId")
    Optional<Pickup> findByIdForUpdate(@Param("pickupId") UUID pickupId);

    /**
     * Retrieve only parent DonationRequest and FoodDonation IDs for a pickup without
     * hydrating Pickup, DonationRequest, or FoodDonation entities into the Hibernate
     * first-level persistence context before acquiring pessimistic locks.
     *
     * @param pickupId ID of the pickup
     * @return Optional containing the scalar parent IDs
     */
    @Query("SELECT p.donationRequest.id AS donationRequestId, " +
           "p.donationRequest.foodDonation.id AS foodDonationId " +
           "FROM Pickup p WHERE p.id = :pickupId")
    Optional<PickupReferenceIds> findReferenceIdsById(@Param("pickupId") UUID pickupId);
}
