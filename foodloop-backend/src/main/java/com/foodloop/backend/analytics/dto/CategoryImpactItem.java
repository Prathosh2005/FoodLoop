package com.foodloop.backend.analytics.dto;

import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.QuantityUnit;

import java.math.BigDecimal;

/**
 * Aggregated verified collection count and recorded collected quantity for a food category and unit.
 */
public class CategoryImpactItem {

    private FoodCategory foodCategory;
    private QuantityUnit quantityUnit;
    private long verifiedCollectionCount;
    private BigDecimal recordedCollectedQuantity;

    public CategoryImpactItem() {
    }

    public CategoryImpactItem(
            FoodCategory foodCategory,
            QuantityUnit quantityUnit,
            long verifiedCollectionCount,
            BigDecimal recordedCollectedQuantity
    ) {
        this.foodCategory = foodCategory;
        this.quantityUnit = quantityUnit;
        this.verifiedCollectionCount = verifiedCollectionCount;
        this.recordedCollectedQuantity = recordedCollectedQuantity;
    }

    public FoodCategory getFoodCategory() {
        return foodCategory;
    }

    public void setFoodCategory(FoodCategory foodCategory) {
        this.foodCategory = foodCategory;
    }

    public QuantityUnit getQuantityUnit() {
        return quantityUnit;
    }

    public void setQuantityUnit(QuantityUnit quantityUnit) {
        this.quantityUnit = quantityUnit;
    }

    public long getVerifiedCollectionCount() {
        return verifiedCollectionCount;
    }

    public void setVerifiedCollectionCount(long verifiedCollectionCount) {
        this.verifiedCollectionCount = verifiedCollectionCount;
    }

    public BigDecimal getRecordedCollectedQuantity() {
        return recordedCollectedQuantity;
    }

    public void setRecordedCollectedQuantity(BigDecimal recordedCollectedQuantity) {
        this.recordedCollectedQuantity = recordedCollectedQuantity;
    }
}
