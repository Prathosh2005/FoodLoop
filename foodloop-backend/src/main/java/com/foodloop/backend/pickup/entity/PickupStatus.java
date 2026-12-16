package com.foodloop.backend.pickup.entity;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle status of a scheduled surplus food pickup.
 * Enforces valid state transitions and identifies statuses that block replacement pickups.
 * Transition to {@link #COMPLETED} is reserved exclusively for Module 6 QR collection verification.
 */
public enum PickupStatus {
    SCHEDULED,
    CONFIRMED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED,
    FAILED;

    private static final Map<PickupStatus, Set<PickupStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(PickupStatus.class);

    private static final Set<PickupStatus> BLOCKING_STATUSES =
            Collections.unmodifiableSet(EnumSet.of(SCHEDULED, CONFIRMED, IN_PROGRESS, COMPLETED));

    static {
        ALLOWED_TRANSITIONS.put(SCHEDULED, Collections.unmodifiableSet(EnumSet.of(CONFIRMED, CANCELLED, FAILED)));
        ALLOWED_TRANSITIONS.put(
                CONFIRMED,
                Collections.unmodifiableSet(EnumSet.of(IN_PROGRESS, SCHEDULED, CANCELLED, FAILED))
        );
        ALLOWED_TRANSITIONS.put(IN_PROGRESS, Collections.unmodifiableSet(EnumSet.of(FAILED, COMPLETED)));
        ALLOWED_TRANSITIONS.put(COMPLETED, Collections.emptySet());
        ALLOWED_TRANSITIONS.put(CANCELLED, Collections.emptySet());
        ALLOWED_TRANSITIONS.put(FAILED, Collections.emptySet());
    }

    /**
     * Checks whether transitioning from this status to {@code targetStatus} is permitted.
     *
     * @param targetStatus desired next status
     * @return true if valid, false otherwise
     */
    public boolean canTransitionTo(PickupStatus targetStatus) {
        if (targetStatus == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(this, Collections.emptySet()).contains(targetStatus);
    }

    /**
     * Returns an immutable set of allowed next statuses from this status.
     *
     * @return immutable set of allowed target statuses
     */
    public Set<PickupStatus> getAllowedTransitions() {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Collections.emptySet());
    }

    /**
     * Indicates whether this status is terminal (no further transitions allowed).
     *
     * @return true if terminal
     */
    public boolean isTerminal() {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Collections.emptySet()).isEmpty();
    }

    /**
     * Returns the immutable set of pickup statuses that prevent creating a replacement pickup
     * on the same {@code DonationRequest}.
     *
     * @return immutable set containing SCHEDULED, CONFIRMED, IN_PROGRESS, and COMPLETED
     */
    public static Set<PickupStatus> getBlockingStatuses() {
        return BLOCKING_STATUSES;
    }

    /**
     * Indicates whether a pickup in this status blocks scheduling a replacement pickup.
     *
     * @return true if SCHEDULED, CONFIRMED, IN_PROGRESS, or COMPLETED
     */
    public boolean isBlocking() {
        return BLOCKING_STATUSES.contains(this);
    }

    /**
     * Indicates whether a pickup in this status allows scheduling a replacement pickup.
     *
     * @return true for CANCELLED and FAILED, false otherwise
     */
    public boolean permitsReplacement() {
        return !isBlocking();
    }
}
