package com.foodloop.backend.notification.controller;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.notification.dto.MarkAllReadResponse;
import com.foodloop.backend.notification.dto.NotificationResponse;
import com.foodloop.backend.notification.dto.UnreadNotificationCountResponse;
import com.foodloop.backend.notification.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller exposing persistent in-app notification endpoints for the authenticated user.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<PagedResponse<NotificationResponse>>> getMyNotifications(
            @RequestParam(required = false) Boolean read,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PagedResponse<NotificationResponse> response = notificationService.getMyNotifications(read, page, size);
        return ResponseEntity.ok(ApiResponse.success("Notifications retrieved successfully", response));
    }

    @GetMapping("/my/unread-count")
    public ResponseEntity<ApiResponse<UnreadNotificationCountResponse>> getMyUnreadCount() {
        UnreadNotificationCountResponse response = notificationService.getMyUnreadCount();
        return ResponseEntity.ok(ApiResponse.success("Unread notification count retrieved successfully", response));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(@PathVariable UUID notificationId) {
        NotificationResponse response = notificationService.markAsRead(notificationId);
        return ResponseEntity.ok(ApiResponse.success("Notification marked as read", response));
    }

    @PatchMapping("/my/read-all")
    public ResponseEntity<ApiResponse<MarkAllReadResponse>> markAllAsRead() {
        MarkAllReadResponse response = notificationService.markAllAsRead();
        return ResponseEntity.ok(ApiResponse.success("All unread notifications marked as read", response));
    }
}
