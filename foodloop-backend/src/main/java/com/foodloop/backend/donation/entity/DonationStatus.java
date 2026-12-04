package com.foodloop.backend.donation.entity;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle status of a surplus food donation listing.
 * Enforces valid state transitions across the donation workflow.
 */
public enum DonationStatus {
    DRAFT,
    AVAILABLE,
    FULLY_RESERVED,
    EXPIRED,
    CANCELLED,
    COMPLETED;

    private static final Map<DonationStatus, Set<DonationStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(DonationStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(DRAFT, EnumSet.of(AVAILABLE, CANCELLED));
        ALLOWED_TRANSITIONS.put(AVAILABLE, EnumSet.of(FULLY_RESERVED, EXPIRED, CANCELLED));
        ALLOWED_TRANSITIONS.put(FULLY_RESERVED, EnumSet.of(AVAILABLE, COMPLETED, EXPIRED, CANCELLED));
        ALLOWED_TRANSITIONS.put(EXPIRED, EnumSet.noneOf(DonationStatus.class));
        ALLOWED_TRANSITIONS.put(CANCELLED, EnumSet.noneOf(DonationStatus.class));
        ALLOWED_TRANSITIONS.put(COMPLETED, EnumSet.noneOf(DonationStatus.class));
    }

    /**
     * Checks whether transitioning from this status to the target status is permitted.
     *
     * @param targetStatus desired next status
     * @return true if the transition is valid, false otherwise
     */
    public boolean canTransitionTo(DonationStatus targetStatus) {
        if (targetStatus == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(DonationStatus.class)).contains(targetStatus);
    }

    /**
     * Returns the immutable set of allowed next statuses from this status.
     *
     * @return allowed target statuses
     */
    public Set<DonationStatus> getAllowedTransitions() {
        return EnumSet.copyOf(ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(DonationStatus.class)));
    }

    /**
     * Indicates whether this status is a terminal lifecycle state.
     *
     * @return true if no further transitions are allowed
     */
    public boolean isTerminal() {
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(DonationStatus.class)).isEmpty();
    }
}
