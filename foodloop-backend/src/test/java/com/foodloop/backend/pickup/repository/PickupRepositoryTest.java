package com.foodloop.backend.pickup.repository;

import com.foodloop.backend.pickup.entity.PickupStatus;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PickupRepositoryTest {

    @Test
    @DisplayName("Should validate JOIN FETCH query on findByIdWithDetails")
    void shouldValidateFindByIdWithDetailsQuery() throws NoSuchMethodException {
        Method method = PickupRepository.class.getMethod("findByIdWithDetails", UUID.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        String jpql = query.value();
        assertTrue(jpql.contains("JOIN FETCH p.donationRequest r"));
        assertTrue(jpql.contains("JOIN FETCH r.foodDonation d"));
        assertTrue(jpql.contains("JOIN FETCH d.providerOrganisation"));
        assertTrue(jpql.contains("JOIN FETCH r.ngoOrganisation"));
    }

    @Test
    @DisplayName("Should configure @EntityGraph on paginated NGO and Provider pickup listings to prevent N+1 queries")
    void shouldConfigureEntityGraphsOnPaginatedListings() throws NoSuchMethodException {
        for (Method m : new Method[]{
                PickupRepository.class.getMethod("findByDonationRequestNgoOrganisationId", UUID.class, Pageable.class),
                PickupRepository.class.getMethod("findByDonationRequestNgoOrganisationIdAndStatus", UUID.class, PickupStatus.class, Pageable.class),
                PickupRepository.class.getMethod("findByDonationRequestFoodDonationProviderOrganisationId", UUID.class, Pageable.class),
                PickupRepository.class.getMethod("findByDonationRequestFoodDonationProviderOrganisationIdAndStatus", UUID.class, PickupStatus.class, Pageable.class)
        }) {
            EntityGraph graph = m.getAnnotation(EntityGraph.class);
            assertNotNull(graph, "Expected @EntityGraph on " + m.getName());
            assertArrayEquals(
                    new String[]{
                            "donationRequest",
                            "donationRequest.foodDonation",
                            "donationRequest.foodDonation.providerOrganisation",
                            "donationRequest.ngoOrganisation"
                    },
                    graph.attributePaths()
            );
        }
    }

    @Test
    @DisplayName("Should define exists queries for request blocking statuses and donation active pickups")
    void shouldDefineExistsMethods() throws NoSuchMethodException {
        Method byRequest = PickupRepository.class.getMethod(
                "existsByDonationRequestIdAndStatusIn", UUID.class, Collection.class
        );
        assertEquals(boolean.class, byRequest.getReturnType());

        Method byDonation = PickupRepository.class.getMethod(
                "existsByDonationRequestFoodDonationIdAndStatusIn", UUID.class, Collection.class
        );
        assertEquals(boolean.class, byDonation.getReturnType());
    }

    @Test
    @DisplayName("Should configure @Lock(PESSIMISTIC_WRITE) on findByIdForUpdate")
    void shouldConfigurePessimisticWriteLockOnFindByIdForUpdate() throws NoSuchMethodException {
        Method method = PickupRepository.class.getMethod("findByIdForUpdate", UUID.class);
        Lock lockAnnotation = method.getAnnotation(Lock.class);
        Query queryAnnotation = method.getAnnotation(Query.class);

        assertNotNull(lockAnnotation);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lockAnnotation.value());
        assertNotNull(queryAnnotation);
        assertTrue(queryAnnotation.value().contains("p.id = :pickupId"));
    }

    @Test
    @DisplayName("Should configure scalar projection preflight findReferenceIdsById without entity hydration or joins")
    void shouldConfigureScalarProjectionPreflightFindReferenceIdsById() throws NoSuchMethodException {
        Method method = PickupRepository.class.getMethod("findReferenceIdsById", UUID.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertNull(method.getAnnotation(EntityGraph.class));
        assertNull(method.getAnnotation(Lock.class));
        assertEquals(java.util.Optional.class, method.getReturnType());
        assertTrue(method.getGenericReturnType().getTypeName().contains(PickupReferenceIds.class.getName()));

        String jpql = query.value();
        assertTrue(jpql.contains("p.donationRequest.id AS donationRequestId"));
        assertTrue(jpql.contains("p.donationRequest.foodDonation.id AS foodDonationId"));
        assertFalse(jpql.contains("JOIN FETCH"));

        assertEquals(UUID.class, PickupReferenceIds.class.getMethod("getDonationRequestId").getReturnType());
        assertEquals(UUID.class, PickupReferenceIds.class.getMethod("getFoodDonationId").getReturnType());
    }
}
