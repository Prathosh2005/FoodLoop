package com.foodloop.backend.verification.entity;

/**
 * Lifecycle state of a single-use QR collection verification token.
 */
public enum PickupVerificationTokenStatus {
    ACTIVE,
    REPLACED,
    CONSUMED
}
