package com.foodloop.backend.notification.entity;

import com.foodloop.backend.common.base.BaseEntity;
import com.foodloop.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Persistent in-app notification belonging to a single {@link User} recipient.
 * Unread state is represented by {@code readAt == null}. No cascade deletes are configured.
 */
@Entity
@Table(
        name = "notifications",
        indexes = {
                @Index(name = "idx_notifications_recipient", columnList = "recipient_user_id"),
                @Index(name = "idx_notifications_recipient_created", columnList = "recipient_user_id, created_at"),
                @Index(
                        name = "idx_notifications_recipient_read_created",
                        columnList = "recipient_user_id, read_at, created_at"
                ),
                @Index(
                        name = "idx_notifications_related_entity",
                        columnList = "related_entity_type, related_entity_id"
                )
        }
)
public class Notification extends BaseEntity {

    @NotNull(message = "Notification recipient is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "recipient_user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_notifications_recipient_user")
    )
    private User recipient;

    @NotNull(message = "Notification type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 50)
    private NotificationType type;

    @NotBlank(message = "Notification title is required")
    @Size(max = 150, message = "Notification title cannot exceed 150 characters")
    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @NotBlank(message = "Notification message is required")
    @Size(max = 500, message = "Notification message cannot exceed 500 characters")
    @Column(name = "message", nullable = false, length = 500)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "related_entity_type", length = 40)
    private NotificationRelatedEntityType relatedEntityType;

    @Column(name = "related_entity_id")
    private UUID relatedEntityId;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Version
    @Column(name = "version")
    private Long version;

    protected Notification() {
        super();
    }

    public Notification(
            User recipient,
            NotificationType type,
            String title,
            String message,
            NotificationRelatedEntityType relatedEntityType,
            UUID relatedEntityId
    ) {
        super();
        this.recipient = recipient;
        this.type = type;
        this.title = title;
        this.message = message;
        this.relatedEntityType = relatedEntityType;
        this.relatedEntityId = relatedEntityId;
    }

    /**
     * Marks this notification as read idempotently. Preserves the original {@code readAt}
     * timestamp if already marked as read.
     *
     * @param timestamp current timestamp
     * @return true if this call transitioned the notification from unread to read, false if already read
     */
    public boolean markAsRead(LocalDateTime timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("Read timestamp cannot be null");
        }
        if (this.readAt != null) {
            return false;
        }
        this.readAt = timestamp;
        return true;
    }

    public boolean isRead() {
        return this.readAt != null;
    }

    public User getRecipient() {
        return recipient;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public NotificationRelatedEntityType getRelatedEntityType() {
        return relatedEntityType;
    }

    public UUID getRelatedEntityId() {
        return relatedEntityId;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    public Long getVersion() {
        return version;
    }
}
