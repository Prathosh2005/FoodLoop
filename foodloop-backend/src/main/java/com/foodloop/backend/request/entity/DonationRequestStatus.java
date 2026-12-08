package com.foodloop.backend.request.entity;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle status of an NGO donation request.
 * Enforces valid state transitions: only PENDING requests may be APPROVED, REJECTED, or CANCELLED.
 */
public enum DonationRequestStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED;

    private static final Map<DonationRequestStatus, Set<DonationRequestStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(DonationRequestStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(PENDING, EnumSet.of(APPROVED, REJECTED, CANCELLED));
        ALLOWED_TRANSITIONS.put(APPROVED, EnumSet.noneOf(DonationRequestStatus.class));
        ALLOWED_TRANSITIONS.put(REJECTED, EnumSet.noneOf(DonationRequestStatus.class));
        ALLOWED_TRANSITIONS.put(CANCELLED, EnumSet.noneOf(DonationRequestStatus.class));
    }

    /**
     * Checks whether transitioning from this status to {@code targetStatus} is permitted.
     *
     * @param targetStatus desired next status
     * @return true if valid, false otherwise
     */
    public boolean canTransitionTo(DonationRequestStatus targetStatus) {
        if (targetStatus == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(DonationRequestStatus.class))
                .contains(targetStatus);
    }

    /**
     * Returns an immutable copy of allowed next statuses from this status.
     *
     * @return allowed target statuses
     */
    public Set<DonationRequestStatus> getAllowedTransitions() {
        return EnumSet.copyOf(ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(DonationRequestStatus.class)));
    }

    /**
     * Indicates whether this status is terminal (no further transitions allowed).
     *
     * @return true if terminal
     */
    public boolean isTerminal() {
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(DonationRequestStatus.class)).isEmpty();
    }

    /**
     * Indicates whether this request is active (prevents duplicate requests from the same NGO).
     *
     * @return true if PENDING or APPROVED
     */
    public boolean isActive() {
        return this == PENDING || this == APPROVED;
    }
}
