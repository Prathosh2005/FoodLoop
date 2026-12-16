package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.FoodCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Custom repository operations for NGO food donation discovery that filter and sort
 * efficiently by persisted remaining quantity without per-row aggregate subqueries.
 */
public interface FoodDonationRepositoryCustom {

    Page<DiscoverableFoodDonationResult> findDiscoverableDonations(
            LocalDateTime currentTime,
            FoodCategory category,
            String keywordPattern,
            BigDecimal minQuantity,
            LocalDateTime availableBefore,
            Pageable pageable
    );
}
