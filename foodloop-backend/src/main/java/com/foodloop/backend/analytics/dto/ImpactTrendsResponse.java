package com.foodloop.backend.analytics.dto;

import com.foodloop.backend.organization.entity.OrganisationType;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Daily trend breakdown of QR-verified completed collections for an organisation over a validated date window.
 */
public class ImpactTrendsResponse {

    private UUID organisationId;
    private String organisationName;
    private OrganisationType organisationType;
    private LocalDate from;
    private LocalDate to;
    private String quantitySemantics;
    private long totalVerifiedCollections;
    private List<TrendDataPoint> trends;

    public ImpactTrendsResponse() {
    }

    public ImpactTrendsResponse(
            UUID organisationId,
            String organisationName,
            OrganisationType organisationType,
            LocalDate from,
            LocalDate to,
            String quantitySemantics,
            long totalVerifiedCollections,
            List<TrendDataPoint> trends
    ) {
        this.organisationId = organisationId;
        this.organisationName = organisationName;
        this.organisationType = organisationType;
        this.from = from;
        this.to = to;
        this.quantitySemantics = quantitySemantics;
        this.totalVerifiedCollections = totalVerifiedCollections;
        this.trends = trends;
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

    public LocalDate getFrom() {
        return from;
    }

    public void setFrom(LocalDate from) {
        this.from = from;
    }

    public LocalDate getTo() {
        return to;
    }

    public void setTo(LocalDate to) {
        this.to = to;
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

    public List<TrendDataPoint> getTrends() {
        return trends;
    }

    public void setTrends(List<TrendDataPoint> trends) {
        this.trends = trends;
    }
}
