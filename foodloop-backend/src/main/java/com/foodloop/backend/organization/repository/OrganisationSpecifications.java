package com.foodloop.backend.organization.repository;

import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * JPA Criteria {@link Specification} builders for administrative {@link Organisation} queries.
 */
public final class OrganisationSpecifications {

    private OrganisationSpecifications() {
    }

    /**
     * Builds a dynamic specification filtering organisations by optional verification status,
     * optional organisation type, and optional escaped lowercase LIKE keyword across name, email,
     * and registration number.
     */
    public static Specification<Organisation> withAdminFilters(
            OrganisationVerificationStatus status,
            OrganisationType type,
            String keywordPattern
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("verificationStatus"), status));
            }

            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }

            if (keywordPattern != null && !keywordPattern.isBlank()) {
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), keywordPattern, '\\'),
                        cb.like(cb.lower(root.get("email")), keywordPattern, '\\'),
                        cb.like(cb.lower(root.get("registrationNumber")), keywordPattern, '\\')
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
