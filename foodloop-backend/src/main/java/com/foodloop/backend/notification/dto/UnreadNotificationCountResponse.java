package com.foodloop.backend.notification.dto;

/**
 * Response DTO containing the authenticated user's unread notification count.
 */
public class UnreadNotificationCountResponse {

    private long unreadCount;

    public UnreadNotificationCountResponse() {
    }

    public UnreadNotificationCountResponse(long unreadCount) {
        this.unreadCount = unreadCount;
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = unreadCount;
    }
}
