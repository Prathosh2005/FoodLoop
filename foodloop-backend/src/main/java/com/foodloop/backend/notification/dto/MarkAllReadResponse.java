package com.foodloop.backend.notification.dto;

/**
 * Response DTO reporting how many unread notifications were marked as read.
 */
public class MarkAllReadResponse {

    private int updatedCount;

    public MarkAllReadResponse() {
    }

    public MarkAllReadResponse(int updatedCount) {
        this.updatedCount = updatedCount;
    }

    public int getUpdatedCount() {
        return updatedCount;
    }

    public void setUpdatedCount(int updatedCount) {
        this.updatedCount = updatedCount;
    }
}
