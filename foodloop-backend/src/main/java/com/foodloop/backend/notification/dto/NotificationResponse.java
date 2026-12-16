package com.foodloop.backend.notification.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodloop.backend.notification.entity.Notification;
import com.foodloop.backend.notification.entity.NotificationRelatedEntityType;
import com.foodloop.backend.notification.entity.NotificationType;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Safe API response DTO representing an in-app notification for the authenticated recipient.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class NotificationResponse {

    private UUID id;
    private NotificationType type;
    private String title;
    private String message;
    private NotificationRelatedEntityType relatedEntityType;
    private UUID relatedEntityId;
    private boolean read;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;

    public NotificationResponse() {
    }

    public NotificationResponse(
            UUID id,
            NotificationType type,
            String title,
            String message,
            NotificationRelatedEntityType relatedEntityType,
            UUID relatedEntityId,
            boolean read,
            LocalDateTime readAt,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.message = message;
        this.relatedEntityType = relatedEntityType;
        this.relatedEntityId = relatedEntityId;
        this.read = read;
        this.readAt = readAt;
        this.createdAt = createdAt;
    }

    public static NotificationResponse fromEntity(Notification notification) {
        if (notification == null) {
            return null;
        }
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getRelatedEntityType(),
                notification.getRelatedEntityId(),
                notification.isRead(),
                notification.getReadAt(),
                notification.getCreatedAt()
        );
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public NotificationType getType() {
        return type;
    }

    public void setType(NotificationType type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public NotificationRelatedEntityType getRelatedEntityType() {
        return relatedEntityType;
    }

    public void setRelatedEntityType(NotificationRelatedEntityType relatedEntityType) {
        this.relatedEntityType = relatedEntityType;
    }

    public UUID getRelatedEntityId() {
        return relatedEntityId;
    }

    public void setRelatedEntityId(UUID relatedEntityId) {
        this.relatedEntityId = relatedEntityId;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    public void setReadAt(LocalDateTime readAt) {
        this.readAt = readAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
