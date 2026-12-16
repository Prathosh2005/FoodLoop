package com.foodloop.backend.organization.repository;

import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OrganisationRepositoryTest {

    @Test
    @DisplayName("OrganisationRepository should extend JpaSpecificationExecutor and configure findByIdWithReviewer JOIN FETCH")
    void shouldConfigureSpecificationsAndReviewerFetch() throws NoSuchMethodException {
        assertTrue(JpaSpecificationExecutor.class.isAssignableFrom(OrganisationRepository.class));

        Method detailMethod = OrganisationRepository.class.getMethod("findByIdWithReviewer", UUID.class);
        Query query = detailMethod.getAnnotation(Query.class);
        assertNotNull(query);
        assertTrue(query.value().contains("LEFT JOIN FETCH o.reviewedBy"));
        assertTrue(query.value().contains("o.id = :id"));
    }

    @Test
    @DisplayName("OrganisationSpecifications should filter by optional status, type, and escaped LIKE keyword")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void specificationsShouldBuildExpectedPredicates() {
        Root<Organisation> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path statusPath = mock(Path.class);
        Path typePath = mock(Path.class);
        Path namePath = mock(Path.class);
        Path emailPath = mock(Path.class);
        Path regPath = mock(Path.class);

        when(root.get("verificationStatus")).thenReturn(statusPath);
        when(root.get("type")).thenReturn(typePath);
        when(root.get("name")).thenReturn(namePath);
        when(root.get("email")).thenReturn(emailPath);
        when(root.get("registrationNumber")).thenReturn(regPath);
        when(cb.lower(any())).thenReturn(mock(jakarta.persistence.criteria.Expression.class));
        when(cb.equal(any(), any())).thenReturn(mock(Predicate.class));
        when(cb.like(any(), any(String.class), eq('\\'))).thenReturn(mock(Predicate.class));
        when(cb.or(any(Predicate[].class))).thenReturn(mock(Predicate.class));
        when(cb.and(any(Predicate[].class))).thenReturn(mock(Predicate.class));

        Specification<Organisation> spec = OrganisationSpecifications.withAdminFilters(
                OrganisationVerificationStatus.PENDING,
                OrganisationType.PROVIDER,
                "%kitchen%"
        );

        assertNotNull(spec.toPredicate(root, query, cb));
        verify(cb).equal(statusPath, OrganisationVerificationStatus.PENDING);
        verify(cb).equal(typePath, OrganisationType.PROVIDER);
        verify(cb, times(3)).like(any(), eq("%kitchen%"), eq('\\'));
    }
}
