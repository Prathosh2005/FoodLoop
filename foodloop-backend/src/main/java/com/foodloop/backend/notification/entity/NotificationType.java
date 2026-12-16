package com.foodloop.backend.notification.entity;

/**
 * Supported in-app notification event types across FoodLoop donation request,
 * pickup, and QR collection verification workflows.
 */
public enum NotificationType {
    DONATION_CANCELLED,
    DONATION_REQUEST_CREATED,
    DONATION_REQUEST_APPROVED,
    DONATION_REQUEST_REJECTED,
    DONATION_REQUEST_CANCELLED,
    PICKUP_SCHEDULED,
    PICKUP_CONFIRMED,
    PICKUP_RESCHEDULED,
    PICKUP_STARTED,
    PICKUP_CANCELLED,
    PICKUP_FAILED,
    PICKUP_COMPLETED,
    ORGANISATION_VERIFIED,
    ORGANISATION_REJECTED
}
