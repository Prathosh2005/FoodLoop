package com.foodloop.backend.analytics.dto;

import com.foodloop.backend.donation.entity.QuantityUnit;

import java.math.BigDecimal;

/**
 * Aggregated verified collection count and recorded collected quantity for a single {@link QuantityUnit}.
 */
public class UnitQuantitySummary {

    private QuantityUnit quantityUnit;
    private long verifiedCollectionCount;
    private BigDecimal recordedCollectedQuantity;

    public UnitQuantitySummary() {
    }

    public UnitQuantitySummary(
            QuantityUnit quantityUnit,
            long verifiedCollectionCount,
            BigDecimal recordedCollectedQuantity
    ) {
        this.quantityUnit = quantityUnit;
        this.verifiedCollectionCount = verifiedCollectionCount;
        this.recordedCollectedQuantity = recordedCollectedQuantity;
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
