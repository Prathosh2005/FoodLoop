package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Data access repository for FoodDonation entities.
 */
@Repository
public interface FoodDonationRepository extends JpaRepository<FoodDonation, UUID> {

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
}
