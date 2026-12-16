package com.foodloop.backend.verification.repository;

import com.foodloop.backend.verification.entity.CollectionVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Data access repository for permanent {@link CollectionVerification} audit records.
 */
@Repository
public interface CollectionVerificationRepository extends JpaRepository<CollectionVerification, UUID> {

    boolean existsByPickupId(UUID pickupId);

    Optional<CollectionVerification> findByPickupId(UUID pickupId);

    long countByPickupId(UUID pickupId);

    @Query("SELECT cv FROM CollectionVerification cv " +
           "JOIN FETCH cv.pickup p " +
           "JOIN FETCH cv.verifiedByUser " +
           "JOIN FETCH cv.ngoOrganisation " +
           "JOIN FETCH cv.providerOrganisation " +
           "WHERE p.id = :pickupId")
    Optional<CollectionVerification> findByPickupIdWithDetails(@Param("pickupId") UUID pickupId);
}
