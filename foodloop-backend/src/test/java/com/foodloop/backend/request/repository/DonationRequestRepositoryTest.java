package com.foodloop.backend.request.repository;

import com.foodloop.backend.request.entity.DonationRequestStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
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
}
