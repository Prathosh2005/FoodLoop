package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FoodDonationSpecificationsTest {

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test
    @DisplayName("Should build core discoverability predicates and optional filters without unnecessary predicates")
    void shouldBuildCoreAndOptionalPredicates() {
        Root<FoodDonation> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Join<Object, Object> orgJoin = mock(Join.class);

        Path statusPath = mock(Path.class);
        Path quantityPath = mock(Path.class);
        Path availableUntilPath = mock(Path.class);
        Path categoryPath = mock(Path.class);
        Path titlePath = mock(Path.class);
        Path descriptionPath = mock(Path.class);
        Path orgTypePath = mock(Path.class);
        Path orgVerifPath = mock(Path.class);

        when(root.join("providerOrganisation", JoinType.INNER)).thenReturn(orgJoin);
        when(root.get("status")).thenReturn(statusPath);
        when(root.get("quantity")).thenReturn(quantityPath);
        when(root.get("availableUntil")).thenReturn(availableUntilPath);
        when(root.get("foodCategory")).thenReturn(categoryPath);
        when(root.get("title")).thenReturn(titlePath);
        when(root.get("description")).thenReturn(descriptionPath);
        when(orgJoin.get("type")).thenReturn(orgTypePath);
        when(orgJoin.get("verificationStatus")).thenReturn(orgVerifPath);

        Expression<String> lowerTitle = mock(Expression.class);
        Expression<String> coalesceDesc = mock(Expression.class);
        Expression<String> lowerDesc = mock(Expression.class);
        when(cb.lower(titlePath)).thenReturn(lowerTitle);
        when(cb.coalesce(descriptionPath, "")).thenReturn(coalesceDesc);
        when(cb.lower(coalesceDesc)).thenReturn(lowerDesc);

        Predicate dummyPredicate = mock(Predicate.class);
        when(cb.equal(any(), any())).thenReturn(dummyPredicate);
        when(cb.greaterThan(any(), any(Comparable.class))).thenReturn(dummyPredicate);
        when(cb.greaterThanOrEqualTo(any(), any(Comparable.class))).thenReturn(dummyPredicate);
        when(cb.lessThanOrEqualTo(any(), any(Comparable.class))).thenReturn(dummyPredicate);
        when(cb.like(any(Expression.class), any(String.class), eq('\\'))).thenReturn(dummyPredicate);
        when(cb.or(any(Predicate.class), any(Predicate.class))).thenReturn(dummyPredicate);
        when(cb.and(any(Predicate[].class))).thenReturn(dummyPredicate);

        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 10, 0);
        LocalDateTime deadline = now.plusHours(5);
        BigDecimal minQty = new BigDecimal("5.00");

        Specification<FoodDonation> spec = FoodDonationSpecifications.isDiscoverable(
                now,
                FoodCategory.BAKERY,
                "%bread%",
                minQty,
                deadline
        );

        Predicate result = spec.toPredicate(root, query, cb);
        assertNotNull(result);

        verify(cb).equal(statusPath, DonationStatus.AVAILABLE);
        verify(cb).greaterThan(quantityPath, BigDecimal.ZERO);
        verify(cb).greaterThan(availableUntilPath, now);
        verify(cb).equal(orgTypePath, OrganisationType.PROVIDER);
        verify(cb).equal(orgVerifPath, OrganisationVerificationStatus.VERIFIED);
        verify(cb).equal(categoryPath, FoodCategory.BAKERY);
        verify(cb).greaterThanOrEqualTo(quantityPath, minQty);
        verify(cb).lessThanOrEqualTo(availableUntilPath, deadline);
        verify(cb).like(lowerTitle, "%bread%", '\\');
        verify(cb).like(lowerDesc, "%bread%", '\\');
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test
    @DisplayName("Should omit optional predicates when optional filters are null")
    void shouldOmitOptionalPredicatesWhenNull() {
        Root<FoodDonation> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Join<Object, Object> orgJoin = mock(Join.class);

        when(root.join("providerOrganisation", JoinType.INNER)).thenReturn(orgJoin);
        when(root.get("status")).thenReturn(mock(Path.class));
        when(root.get("quantity")).thenReturn(mock(Path.class));
        when(root.get("availableUntil")).thenReturn(mock(Path.class));
        when(orgJoin.get("type")).thenReturn(mock(Path.class));
        when(orgJoin.get("verificationStatus")).thenReturn(mock(Path.class));

        Predicate dummyPredicate = mock(Predicate.class);
        when(cb.equal(any(), any())).thenReturn(dummyPredicate);
        when(cb.greaterThan(any(), any(Comparable.class))).thenReturn(dummyPredicate);
        when(cb.and(any(Predicate[].class))).thenReturn(dummyPredicate);

        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 10, 0);
        Specification<FoodDonation> spec = FoodDonationSpecifications.isDiscoverable(
                now, null, null, null, null
        );

        Predicate result = spec.toPredicate(root, query, cb);
        assertNotNull(result);

        verify(root, never()).get("foodCategory");
        verify(root, never()).get("title");
        verify(root, never()).get("description");
        verify(cb, never()).like(any(Expression.class), any(String.class), eq('\\'));
    }
}
