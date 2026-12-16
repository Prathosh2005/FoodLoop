package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Custom JPQL implementation of {@link FoodDonationRepositoryCustom} using a single grouped
 * {@code LEFT JOIN} aggregate query and batch {@code JOIN FETCH} hydration so discovery never
 * executes per-row aggregate subqueries or N+1 association loads.
 */
public class FoodDonationRepositoryImpl implements FoodDonationRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<DiscoverableFoodDonationResult> findDiscoverableDonations(
            LocalDateTime currentTime,
            FoodCategory category,
            String keywordPattern,
            BigDecimal minQuantity,
            LocalDateTime availableBefore,
            Pageable pageable
    ) {
        StringBuilder fromAndWhere = new StringBuilder(
                "FROM FoodDonation d " +
                "JOIN d.providerOrganisation org " +
                "LEFT JOIN DonationRequest r ON r.foodDonation = d AND r.status = :approvedStatus " +
                "WHERE d.status = :availableStatus " +
                "AND d.quantity > :zero " +
                "AND d.availableUntil > :currentTime " +
                "AND org.type = :providerType " +
                "AND org.verificationStatus = :verifiedStatus"
        );

        if (category != null) {
            fromAndWhere.append(" AND d.foodCategory = :category");
        }
        if (availableBefore != null) {
            fromAndWhere.append(" AND d.availableUntil <= :availableBefore");
        }
        if (keywordPattern != null) {
            fromAndWhere.append(
                    " AND (LOWER(d.title) LIKE :keywordPattern ESCAPE '\\'" +
                    " OR LOWER(COALESCE(d.description, '')) LIKE :keywordPattern ESCAPE '\\')"
            );
        }

        StringBuilder havingClause = new StringBuilder(
                "HAVING (d.quantity - COALESCE(SUM(r.requestedQuantity), :zero)) > :zero"
        );
        boolean hasPositiveMinQuantity = minQuantity != null && minQuantity.compareTo(BigDecimal.ZERO) > 0;
        if (hasPositiveMinQuantity) {
            havingClause.append(" AND (d.quantity - COALESCE(SUM(r.requestedQuantity), :zero)) >= :minQuantity");
        }

        String orderByClause = buildOrderByClause(pageable.getSort());

        String selectJpql =
                "SELECT d.id, COALESCE(SUM(r.requestedQuantity), :zero) " +
                fromAndWhere +
                " GROUP BY d.id, d.quantity, d.createdAt, d.availableUntil " +
                havingClause +
                " " +
                orderByClause;

        TypedQuery<Object[]> selectQuery = entityManager.createQuery(selectJpql, Object[].class);
        bindFilterParameters(selectQuery, currentTime, category, keywordPattern, minQuantity, availableBefore, hasPositiveMinQuantity);
        selectQuery.setFirstResult((int) pageable.getOffset());
        selectQuery.setMaxResults(pageable.getPageSize());

        List<Object[]> rows = selectQuery.getResultList();
        List<DiscoverableFoodDonationResult> content = hydrateOrderedResults(rows);

        return PageableExecutionUtils.getPage(
                content,
                pageable,
                () -> executeCountQuery(
                        fromAndWhere.toString(),
                        havingClause.toString(),
                        currentTime,
                        category,
                        keywordPattern,
                        minQuantity,
                        availableBefore,
                        hasPositiveMinQuantity
                )
        );
    }

    private List<DiscoverableFoodDonationResult> hydrateOrderedResults(List<Object[]> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }

        List<UUID> donationIds = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            donationIds.add((UUID) row[0]);
        }

        List<FoodDonation> hydrated = entityManager.createQuery(
                "SELECT d FROM FoodDonation d JOIN FETCH d.providerOrganisation WHERE d.id IN :ids",
                FoodDonation.class
        ).setParameter("ids", donationIds).getResultList();

        Map<UUID, FoodDonation> donationsById = new HashMap<>(hydrated.size() * 2);
        for (FoodDonation donation : hydrated) {
            donationsById.put(donation.getId(), donation);
        }

        List<DiscoverableFoodDonationResult> results = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            UUID donationId = (UUID) row[0];
            BigDecimal approvedQty = row[1] != null ? (BigDecimal) row[1] : BigDecimal.ZERO;
            FoodDonation donation = donationsById.get(donationId);
            if (donation != null) {
                results.add(new DiscoverableFoodDonationResult(donation, approvedQty));
            }
        }
        return results;
    }

    private long executeCountQuery(
            String fromAndWhere,
            String havingClause,
            LocalDateTime currentTime,
            FoodCategory category,
            String keywordPattern,
            BigDecimal minQuantity,
            LocalDateTime availableBefore,
            boolean hasPositiveMinQuantity
    ) {
        String countJpql =
                "SELECT COUNT(d2.id) FROM FoodDonation d2 WHERE d2.id IN (" +
                "SELECT d.id " +
                fromAndWhere +
                " GROUP BY d.id, d.quantity " +
                havingClause +
                ")";
        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        bindFilterParameters(countQuery, currentTime, category, keywordPattern, minQuantity, availableBefore, hasPositiveMinQuantity);
        Long count = countQuery.getSingleResult();
        return count != null ? count : 0L;
    }

    private void bindFilterParameters(
            TypedQuery<?> query,
            LocalDateTime currentTime,
            FoodCategory category,
            String keywordPattern,
            BigDecimal minQuantity,
            LocalDateTime availableBefore,
            boolean hasPositiveMinQuantity
    ) {
        query.setParameter("approvedStatus", DonationRequestStatus.APPROVED);
        query.setParameter("availableStatus", DonationStatus.AVAILABLE);
        query.setParameter("zero", BigDecimal.ZERO);
        query.setParameter("currentTime", currentTime);
        query.setParameter("providerType", OrganisationType.PROVIDER);
        query.setParameter("verifiedStatus", OrganisationVerificationStatus.VERIFIED);

        if (category != null) {
            query.setParameter("category", category);
        }
        if (availableBefore != null) {
            query.setParameter("availableBefore", availableBefore);
        }
        if (keywordPattern != null) {
            query.setParameter("keywordPattern", keywordPattern);
        }
        if (hasPositiveMinQuantity) {
            query.setParameter("minQuantity", minQuantity);
        }
    }

    private String buildOrderByClause(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ORDER BY d.availableUntil ASC, d.id ASC";
        }

        Sort.Order order = sort.iterator().next();
        String direction = order.isDescending() ? "DESC" : "ASC";
        return switch (order.getProperty()) {
            case "quantity" -> "ORDER BY (d.quantity - COALESCE(SUM(r.requestedQuantity), :zero)) " + direction + ", d.id ASC";
            case "createdAt" -> "ORDER BY d.createdAt " + direction + ", d.id ASC";
            case "availableUntil" -> "ORDER BY d.availableUntil " + direction + ", d.id ASC";
            default -> throw new IllegalArgumentException(
                    "Invalid sort field '" + order.getProperty() + "'. Allowed values: createdAt, availableUntil, quantity"
            );
        };
    }
}
