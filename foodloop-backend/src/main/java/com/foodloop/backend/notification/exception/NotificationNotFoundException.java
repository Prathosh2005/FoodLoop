package com.foodloop.backend.notification.exception;

import com.foodloop.backend.common.exception.ResourceNotFoundException;

import java.util.UUID;

/**
 * Thrown when a notification does not exist or does not belong to the authenticated recipient.
 * Mapped to HTTP 404 via {@link ResourceNotFoundException} to prevent cross-user enumeration.
 */
public class NotificationNotFoundException extends ResourceNotFoundException {

    public NotificationNotFoundException(UUID notificationId) {
        super("Notification", "id", notificationId);
    }
}
