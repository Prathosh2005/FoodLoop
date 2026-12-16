package com.foodloop.backend.notification.controller;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtAuthenticationFilter;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.notification.dto.MarkAllReadResponse;
import com.foodloop.backend.notification.dto.NotificationResponse;
import com.foodloop.backend.notification.dto.UnreadNotificationCountResponse;
import com.foodloop.backend.notification.entity.NotificationRelatedEntityType;
import com.foodloop.backend.notification.entity.NotificationType;
import com.foodloop.backend.notification.exception.NotificationNotFoundException;
import com.foodloop.backend.notification.service.NotificationService;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtService jwtService;

    private String mockValidJwt(String token, UserStatus status) {
        String email = "user@foodloop.org";
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", UserRole.ORGANIZATION_ADMIN, status,
                UUID.randomUUID(), "Helping Hands", OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(details);
        when(jwtService.isTokenValid(token, details)).thenReturn(true);
        return token;
    }

    @Test
    @DisplayName("Notification endpoints require authentication and enforce read/unread, mark-read, read-all, and 404")
    void notificationEndpointsBehaveCorrectly() throws Exception {
        mockMvc.perform(get("/api/notifications/my"))
                .andExpect(status().isUnauthorized());

        String lockedToken = mockValidJwt("locked.jwt", UserStatus.LOCKED);
        mockMvc.perform(get("/api/notifications/my/unread-count")
                        .header("Authorization", "Bearer " + lockedToken))
                .andExpect(status().isUnauthorized());

        String token = mockValidJwt("active.jwt", UserStatus.ACTIVE);
        UUID notificationId = UUID.randomUUID();
        NotificationResponse dto = new NotificationResponse(
                notificationId, NotificationType.PICKUP_CONFIRMED, "Pickup Confirmed",
                "Provider confirmed pickup.", NotificationRelatedEntityType.PICKUP,
                UUID.randomUUID(), false, null, LocalDateTime.now()
        );

        when(notificationService.getMyNotifications(false, 0, 20))
                .thenReturn(new PagedResponse<>(List.of(dto), 0, 20, 1L, 1, true, true, false));
        mockMvc.perform(get("/api/notifications/my")
                        .param("read", "false")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].id").value(notificationId.toString()))
                .andExpect(jsonPath("$.data.content[0].read").value(false));

        when(notificationService.getMyUnreadCount()).thenReturn(new UnreadNotificationCountResponse(5L));
        mockMvc.perform(get("/api/notifications/my/unread-count")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(5));

        NotificationResponse readDto = new NotificationResponse(
                notificationId, NotificationType.PICKUP_CONFIRMED, "Pickup Confirmed",
                "Provider confirmed pickup.", NotificationRelatedEntityType.PICKUP,
                dto.getRelatedEntityId(), true, LocalDateTime.now(), dto.getCreatedAt()
        );
        when(notificationService.markAsRead(notificationId)).thenReturn(readDto);
        mockMvc.perform(patch("/api/notifications/{notificationId}/read", notificationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));

        UUID foreignId = UUID.randomUUID();
        doThrow(new NotificationNotFoundException(foreignId)).when(notificationService).markAsRead(foreignId);
        mockMvc.perform(patch("/api/notifications/{notificationId}/read", foreignId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        when(notificationService.markAllAsRead()).thenReturn(new MarkAllReadResponse(5));
        mockMvc.perform(patch("/api/notifications/my/read-all")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(5));

        doThrow(new IllegalArgumentException("Page size must be between 1 and 50"))
                .when(notificationService).getMyNotifications(null, 0, 100);
        mockMvc.perform(get("/api/notifications/my")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}
