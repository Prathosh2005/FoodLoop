package com.foodloop.backend.organization.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional request DTO used by PLATFORM_ADMIN when approving a PENDING organisation.
 */
public class AdminOrganisationDecisionNoteRequest {

    @Size(max = 500, message = "Review note cannot exceed 500 characters")
    private String reviewNote;

    public AdminOrganisationDecisionNoteRequest() {
    }

    public AdminOrganisationDecisionNoteRequest(String reviewNote) {
        this.reviewNote = reviewNote;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public void setReviewNote(String reviewNote) {
        this.reviewNote = reviewNote;
    }
}
