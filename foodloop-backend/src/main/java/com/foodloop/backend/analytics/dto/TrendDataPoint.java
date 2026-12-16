package com.foodloop.backend.analytics.dto;

import com.foodloop.backend.donation.entity.QuantityUnit;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Aggregated verified collection metrics for a single calendar date and quantity unit.
 */
public class TrendDataPoint {

    private LocalDate date;
    private QuantityUnit quantityUnit;
    private long verifiedCollectionCount;
    private BigDecimal recordedCollectedQuantity;

    public TrendDataPoint() {
    }

    public TrendDataPoint(
            LocalDate date,
            QuantityUnit quantityUnit,
            long verifiedCollectionCount,
            BigDecimal recordedCollectedQuantity
    ) {
        this.date = date;
        this.quantityUnit = quantityUnit;
        this.verifiedCollectionCount = verifiedCollectionCount;
        this.recordedCollectedQuantity = recordedCollectedQuantity;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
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
