package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access repository for FoodDonation entities.
 */
@Repository
public interface FoodDonationRepository extends JpaRepository<FoodDonation, UUID>,
        JpaSpecificationExecutor<FoodDonation>,
        FoodDonationRepositoryCustom {

    /**
     * Retrieve all food donations created by a specific provider organisation.
     *
     * @param providerOrganisationId ID of the provider organisation
     * @return list of matching food donations
     */
    List<FoodDonation> findByProviderOrganisationId(UUID providerOrganisationId);

    /**
     * Retrieve food donations for a provider organisation filtered by donation status.
     *
     * @param providerOrganisationId ID of the provider organisation
     * @param status                 DonationStatus filter
     * @return list of matching food donations
     */
    List<FoodDonation> findByProviderOrganisationIdAndStatus(UUID providerOrganisationId, DonationStatus status);

    /**
     * Retrieve all food donations with a specific status.
     *
     * @param status DonationStatus filter
     * @return list of matching food donations
     */
    List<FoodDonation> findByStatus(DonationStatus status);

    /**
     * Retrieve all food donations belonging to a specific food category.
     *
     * @param foodCategory FoodCategory filter
     * @return list of matching food donations
     */
    List<FoodDonation> findByFoodCategory(FoodCategory foodCategory);

    /**
     * Retrieve food donations matching a status whose collection deadline has not yet passed.
     *
     * @param status      DonationStatus filter
     * @param currentTime reference timestamp
     * @return list of non-expired donations with the given status
     */
    List<FoodDonation> findByStatusAndAvailableUntilAfter(DonationStatus status, LocalDateTime currentTime);

    /**
     * Retrieve all active AVAILABLE donations whose collection deadline is still in the future,
     * ordered by earliest collection deadline first.
     *
     * @param currentTime reference timestamp
     * @return list of active available food donations ordered by urgency
     */
    @Query("SELECT d FROM FoodDonation d " +
           "WHERE d.status = com.foodloop.backend.donation.entity.DonationStatus.AVAILABLE " +
           "AND d.availableUntil > :currentTime " +
           "ORDER BY d.availableUntil ASC")
    List<FoodDonation> findAvailableDonationsBeforeDeadline(@Param("currentTime") LocalDateTime currentTime);

    /**
     * Execute a paginated specification query while eagerly fetching providerOrganisation
     * to avoid N+1 queries when mapping discovery responses.
     *
     * @param spec     dynamic filter specification
     * @param pageable pagination and sorting parameters
     * @return page of matching FoodDonation entities
     */
    @Override
    @EntityGraph(attributePaths = "providerOrganisation")
    Page<FoodDonation> findAll(Specification<FoodDonation> spec, Pageable pageable);

    /**
     * Retrieve a single discoverable food donation by ID, verifying at the database level
     * that it is AVAILABLE, has positive quantity, has not expired, and belongs to a VERIFIED
     * PROVIDER organisation. Uses JOIN FETCH to avoid N+1 queries.
     *
     * @param donationId  ID of the food donation
     * @param currentTime reference timestamp
     * @return Optional containing the discoverable FoodDonation if eligible
     */
    @Query("SELECT d FROM FoodDonation d " +
           "JOIN FETCH d.providerOrganisation org " +
           "WHERE d.id = :donationId " +
           "AND d.status = com.foodloop.backend.donation.entity.DonationStatus.AVAILABLE " +
           "AND d.quantity > 0 " +
           "AND d.availableUntil > :currentTime " +
           "AND org.type = com.foodloop.backend.organization.entity.OrganisationType.PROVIDER " +
           "AND org.verificationStatus = com.foodloop.backend.organization.entity.OrganisationVerificationStatus.VERIFIED")
    Optional<FoodDonation> findDiscoverableById(
            @Param("donationId") UUID donationId,
            @Param("currentTime") LocalDateTime currentTime
    );

    /**
     * Load a FoodDonation row with a PostgreSQL PESSIMISTIC_WRITE lock (SELECT ... FOR UPDATE)
     * to serialize concurrent request submissions and approvals against the same donation.
     *
     * @param donationId ID of the food donation
     * @return Optional containing the locked FoodDonation
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM FoodDonation d WHERE d.id = :donationId")
    Optional<FoodDonation> findByIdForUpdate(@Param("donationId") UUID donationId);
}
