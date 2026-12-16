package com.foodloop.backend.notification.repository;

import com.foodloop.backend.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access repository for {@link Notification} entities.
 * All queries scope results at the database level to {@code recipient_user_id}.
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByRecipientId(UUID recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndReadAtIsNull(UUID recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndReadAtIsNotNull(UUID recipientId, Pageable pageable);

    long countByRecipientIdAndReadAtIsNull(UUID recipientId);

    Optional<Notification> findByIdAndRecipientId(UUID id, UUID recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.readAt = :readAt, n.updatedAt = :readAt " +
           "WHERE n.recipient.id = :recipientId AND n.readAt IS NULL")
    int markAllUnreadAsReadByRecipientId(
            @Param("recipientId") UUID recipientId,
            @Param("readAt") LocalDateTime readAt
    );
}
