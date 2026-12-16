package com.foodloop.backend.request.repository;

import com.foodloop.backend.request.entity.DonationRequestStatus;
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

class DonationRequestRepositoryTest {

    @Test
    @DisplayName("Should validate JPQL for sumApprovedQuantityByDonationId excluding non-APPROVED requests")
    void shouldValidateSumApprovedQuantityQuery() throws NoSuchMethodException {
        Method method = DonationRequestRepository.class.getMethod("sumApprovedQuantityByDonationId", UUID.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        String jpql = query.value();
        assertTrue(jpql.contains("COALESCE(SUM(r.requestedQuantity), 0)"));
        assertTrue(jpql.contains("r.foodDonation.id = :donationId"));
        assertTrue(jpql.contains("DonationRequestStatus.APPROVED"));
    }

    @Test
    @DisplayName("Should configure @EntityGraph and JOIN FETCH queries to prevent N+1 queries")
    void shouldValidateFetchStrategies() throws NoSuchMethodException {
        for (Method m : new Method[]{
                DonationRequestRepository.class.getMethod("findByNgoOrganisationId", UUID.class, Pageable.class),
                DonationRequestRepository.class.getMethod("findByNgoOrganisationIdAndStatus", UUID.class, DonationRequestStatus.class, Pageable.class),
                DonationRequestRepository.class.getMethod("findByFoodDonationId", UUID.class, Pageable.class),
                DonationRequestRepository.class.getMethod("findByFoodDonationIdAndStatus", UUID.class, DonationRequestStatus.class, Pageable.class)
        }) {
            EntityGraph graph = m.getAnnotation(EntityGraph.class);
            assertNotNull(graph, "Expected @EntityGraph on " + m.getName());
            assertEquals(3, graph.attributePaths().length);
        }

        Query ngoDetailQuery = DonationRequestRepository.class
                .getMethod("findByIdAndNgoOrganisationIdWithDetails", UUID.class, UUID.class)
                .getAnnotation(Query.class);
        assertNotNull(ngoDetailQuery);
        assertTrue(ngoDetailQuery.value().contains("JOIN FETCH r.foodDonation"));
        assertTrue(ngoDetailQuery.value().contains("JOIN FETCH r.ngoOrganisation"));

        Query providerDetailQuery = DonationRequestRepository.class
                .getMethod("findByIdWithDetails", UUID.class)
                .getAnnotation(Query.class);
        assertNotNull(providerDetailQuery);
        assertTrue(providerDetailQuery.value().contains("JOIN FETCH r.foodDonation"));
    }

    @Test
    @DisplayName("Should configure @Lock(PESSIMISTIC_WRITE) on findByIdForUpdate")
    void shouldConfigurePessimisticWriteLockOnFindByIdForUpdate() throws NoSuchMethodException {
        Method method = DonationRequestRepository.class.getMethod("findByIdForUpdate", UUID.class);
        Lock lockAnnotation = method.getAnnotation(Lock.class);
        Query queryAnnotation = method.getAnnotation(Query.class);

        assertNotNull(lockAnnotation);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lockAnnotation.value());
        assertNull(method.getAnnotation(EntityGraph.class));
        assertNotNull(queryAnnotation);
        assertTrue(queryAnnotation.value().contains("r.id = :requestId"));
        assertFalse(queryAnnotation.value().contains("JOIN FETCH"));
    }

    @Test
    @DisplayName("Should configure scalar preflight query findFoodDonationIdById without entity hydration or joins")
    void shouldConfigureScalarPreflightQueryForFoodDonationId() throws NoSuchMethodException {
        Method method = DonationRequestRepository.class.getMethod("findFoodDonationIdById", UUID.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertNull(method.getAnnotation(EntityGraph.class));
        assertNull(method.getAnnotation(Lock.class));
        assertEquals(java.util.Optional.class, method.getReturnType());
        assertEquals("java.util.Optional<java.util.UUID>", method.getGenericReturnType().getTypeName());

        String jpql = query.value();
        assertTrue(jpql.contains("SELECT r.foodDonation.id"));
        assertFalse(jpql.contains("JOIN FETCH"));
    }

    @Test
    @DisplayName("Should configure batch approved-quantity projection and deterministic row-lock query")
    void shouldConfigureBatchSumAndDonationRequestLockQuery() throws NoSuchMethodException {
        Method batchMethod = DonationRequestRepository.class.getMethod("sumApprovedQuantitiesByDonationIds", Collection.class);
        Query batchQuery = batchMethod.getAnnotation(Query.class);
        assertNotNull(batchQuery);
        assertTrue(batchQuery.value().contains("GROUP BY r.foodDonation.id"));
        assertTrue(batchQuery.value().contains("DonationRequestStatus.APPROVED"));

        Method lockMethod = DonationRequestRepository.class.getMethod(
                "findByFoodDonationIdAndStatusInForUpdate", UUID.class, Collection.class
        );
        Lock lockAnnotation = lockMethod.getAnnotation(Lock.class);
        Query lockQuery = lockMethod.getAnnotation(Query.class);
        assertNotNull(lockAnnotation);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lockAnnotation.value());
        assertNotNull(lockQuery);
        assertTrue(lockQuery.value().contains("ORDER BY r.id ASC"));
        assertFalse(lockQuery.value().contains("JOIN FETCH"));
    }
}
