package com.foodloop.backend.verification.repository;

import com.foodloop.backend.verification.entity.PickupVerificationToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access repository for {@link PickupVerificationToken} entities.
 */
@Repository
public interface PickupVerificationTokenRepository extends JpaRepository<PickupVerificationToken, UUID> {

    /**
     * Resolve parent hierarchy IDs from a SHA-256 token hash without hydrating entities
     * before pessimistic locking.
     */
    @Query("SELECT t.id AS tokenId, " +
           "p.id AS pickupId, " +
           "r.id AS donationRequestId, " +
           "d.id AS foodDonationId " +
           "FROM PickupVerificationToken t " +
           "JOIN t.pickup p " +
           "JOIN p.donationRequest r " +
           "JOIN r.foodDonation d " +
           "WHERE t.tokenHash = :tokenHash")
    Optional<PickupVerificationTokenReference> findReferenceByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Load a token row with PESSIMISTIC_WRITE lock after locking parent FoodDonation -> DonationRequest -> Pickup.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM PickupVerificationToken t WHERE t.id = :tokenId")
    Optional<PickupVerificationToken> findByIdForUpdate(@Param("tokenId") UUID tokenId);

    /**
     * Lock all ACTIVE tokens for a pickup before issuing a replacement token.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM PickupVerificationToken t " +
           "WHERE t.pickup.id = :pickupId " +
           "AND t.status = com.foodloop.backend.verification.entity.PickupVerificationTokenStatus.ACTIVE")
    List<PickupVerificationToken> findActiveByPickupIdForUpdate(@Param("pickupId") UUID pickupId);

    List<PickupVerificationToken> findByPickupId(UUID pickupId);

    boolean existsByTokenHash(String tokenHash);
}
