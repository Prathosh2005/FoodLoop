package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * JPA Criteria {@link Specification} builders for querying discoverable {@link FoodDonation} listings.
 */
public final class FoodDonationSpecifications {

    private FoodDonationSpecifications() {
    }

    /**
     * Builds a dynamic specification that restricts results to active, non-expired, positive-quantity
     * {@link DonationStatus#AVAILABLE} donations posted by {@link OrganisationVerificationStatus#VERIFIED}
     * {@link OrganisationType#PROVIDER} organisations, plus optional discovery filters.
     *
     * @param currentTime     reference timestamp for expiry checks
     * @param category        optional food category filter
     * @param keywordPattern  optional escaped lowercase LIKE pattern for title/description search
     * @param minQuantity     optional minimum quantity filter
     * @param availableBefore optional upper bound on collection deadline
     * @return combined JPA Specification
     */
    public static Specification<FoodDonation> isDiscoverable(
            LocalDateTime currentTime,
            FoodCategory category,
            String keywordPattern,
            BigDecimal minQuantity,
            LocalDateTime availableBefore
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            Join<FoodDonation, Organisation> providerOrg = root.join("providerOrganisation", JoinType.INNER);

            predicates.add(cb.equal(root.get("status"), DonationStatus.AVAILABLE));
            predicates.add(cb.greaterThan(root.get("quantity"), BigDecimal.ZERO));
            predicates.add(cb.greaterThan(root.get("availableUntil"), currentTime));
            predicates.add(cb.equal(providerOrg.get("type"), OrganisationType.PROVIDER));
            predicates.add(cb.equal(providerOrg.get("verificationStatus"), OrganisationVerificationStatus.VERIFIED));

            if (category != null) {
                predicates.add(cb.equal(root.get("foodCategory"), category));
            }

            if (minQuantity != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("quantity"), minQuantity));
            }

            if (availableBefore != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("availableUntil"), availableBefore));
            }

            if (keywordPattern != null) {
                Expression<String> lowerTitle = cb.lower(root.get("title"));
                Expression<String> lowerDescription = cb.lower(cb.coalesce(root.get("description"), ""));
                predicates.add(cb.or(
                        cb.like(lowerTitle, keywordPattern, '\\'),
                        cb.like(lowerDescription, keywordPattern, '\\')
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
