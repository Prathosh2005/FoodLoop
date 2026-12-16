package com.foodloop.backend.analytics.dto;

import com.foodloop.backend.organization.entity.OrganisationType;

import java.util.List;
import java.util.UUID;

/**
 * Organisation-specific category breakdown of QR-verified completed food collections.
 */
public class CategoryBreakdownResponse {

    private UUID organisationId;
    private String organisationName;
    private OrganisationType organisationType;
    private String quantitySemantics;
    private long totalVerifiedCollections;
    private List<CategoryImpactItem> categories;

    public CategoryBreakdownResponse() {
    }

    public CategoryBreakdownResponse(
            UUID organisationId,
            String organisationName,
            OrganisationType organisationType,
            String quantitySemantics,
            long totalVerifiedCollections,
            List<CategoryImpactItem> categories
    ) {
        this.organisationId = organisationId;
        this.organisationName = organisationName;
        this.organisationType = organisationType;
        this.quantitySemantics = quantitySemantics;
        this.totalVerifiedCollections = totalVerifiedCollections;
        this.categories = categories;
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

    public List<CategoryImpactItem> getCategories() {
        return categories;
    }

    public void setCategories(List<CategoryImpactItem> categories) {
        this.categories = categories;
    }
}
