package com.foodloop.backend.analytics.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.OrganisationType;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Organisation-specific impact overview derived strictly from QR-verified completed collections.
 * Incompatible {@link QuantityUnit} values are never combined and are returned separately in {@code totalsByUnit}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ImpactOverviewResponse {

    private UUID organisationId;
    private String organisationName;
    private OrganisationType organisationType;
    private String quantitySemantics;
    private long totalVerifiedCollections;
    private BigDecimal recordedCollectedQuantity;
    private QuantityUnit quantityUnit;
    private List<UnitQuantitySummary> totalsByUnit;
    private long distinctPartnerOrganisations;
    private long distinctDonationsContributed;

    public ImpactOverviewResponse() {
    }

    public ImpactOverviewResponse(
            UUID organisationId,
            String organisationName,
            OrganisationType organisationType,
            String quantitySemantics,
            long totalVerifiedCollections,
            BigDecimal recordedCollectedQuantity,
            QuantityUnit quantityUnit,
            List<UnitQuantitySummary> totalsByUnit,
            long distinctPartnerOrganisations,
            long distinctDonationsContributed
    ) {
        this.organisationId = organisationId;
        this.organisationName = organisationName;
        this.organisationType = organisationType;
        this.quantitySemantics = quantitySemantics;
        this.totalVerifiedCollections = totalVerifiedCollections;
        this.recordedCollectedQuantity = recordedCollectedQuantity;
        this.quantityUnit = quantityUnit;
        this.totalsByUnit = totalsByUnit;
        this.distinctPartnerOrganisations = distinctPartnerOrganisations;
        this.distinctDonationsContributed = distinctDonationsContributed;
    }

    public UUID getOrganisationId() {
        return organisationId;
    }

    public void setOrganisationId(UUID organisationId) {
        this.organisationId = organisationId;
    }

    public String getOrganisationName() {
        return organisationName;
    }

    public void setOrganisationName(String organisationName) {
        this.organisationName = organisationName;
    }

    public OrganisationType getOrganisationType() {
        return organisationType;
    }

    public void setOrganisationType(OrganisationType organisationType) {
        this.organisationType = organisationType;
    }

    public String getQuantitySemantics() {
        return quantitySemantics;
    }

    public void setQuantitySemantics(String quantitySemantics) {
        this.quantitySemantics = quantitySemantics;
    }

    public long getTotalVerifiedCollections() {
        return totalVerifiedCollections;
    }

    public void setTotalVerifiedCollections(long totalVerifiedCollections) {
        this.totalVerifiedCollections = totalVerifiedCollections;
    }

    public BigDecimal getRecordedCollectedQuantity() {
        return recordedCollectedQuantity;
    }

    public void setRecordedCollectedQuantity(BigDecimal recordedCollectedQuantity) {
        this.recordedCollectedQuantity = recordedCollectedQuantity;
    }

    public QuantityUnit getQuantityUnit() {
        return quantityUnit;
    }

    public void setQuantityUnit(QuantityUnit quantityUnit) {
        this.quantityUnit = quantityUnit;
    }

    public List<UnitQuantitySummary> getTotalsByUnit() {
        return totalsByUnit;
    }

    public void setTotalsByUnit(List<UnitQuantitySummary> totalsByUnit) {
        this.totalsByUnit = totalsByUnit;
    }

    public long getDistinctPartnerOrganisations() {
        return distinctPartnerOrganisations;
    }

    public void setDistinctPartnerOrganisations(long distinctPartnerOrganisations) {
        this.distinctPartnerOrganisations = distinctPartnerOrganisations;
    }

    public long getDistinctDonationsContributed() {
        return distinctDonationsContributed;
    }

    public void setDistinctDonationsContributed(long distinctDonationsContributed) {
        this.distinctDonationsContributed = distinctDonationsContributed;
    }
}
