package com.foodloop.backend.notification.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.notification.dto.MarkAllReadResponse;
import com.foodloop.backend.notification.dto.NotificationResponse;
import com.foodloop.backend.notification.dto.UnreadNotificationCountResponse;
import com.foodloop.backend.notification.entity.Notification;
import com.foodloop.backend.notification.entity.NotificationRelatedEntityType;
import com.foodloop.backend.notification.entity.NotificationType;
import com.foodloop.backend.notification.exception.NotificationNotFoundException;
import com.foodloop.backend.notification.repository.NotificationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import com.foodloop.backend.verification.entity.CollectionVerification;
import com.foodloop.backend.verification.entity.PickupVerificationToken;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-09T11:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;

    private NotificationService notificationService;

    private Organisation providerOrg;
    private Organisation ngoOrg;
    private User providerUser;
    private User ngoUser;
    private FoodDonation donation;
    private DonationRequest request;
    private Pickup pickup;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(notificationRepository, userRepository, FIXED_CLOCK);

        providerOrg = createOrg("City Bakery", OrganisationType.PROVIDER);
        ngoOrg = createOrg("Helping Hands NGO", OrganisationType.NGO);
        providerUser = createUser(providerOrg, "prov@city.com", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);
        ngoUser = createUser(ngoOrg, "ngo@hands.org", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE);

        donation = new FoodDonation(
                "Fresh Bread", "Loaves", FoodCategory.BAKERY, new BigDecimal("20.00"), QuantityUnit.KG,
                FIXED_NOW.minusHours(1), FIXED_NOW.plusHours(5), "Dry", "Gluten", true, "12 St",
                DonationStatus.AVAILABLE, providerOrg
        );
        ReflectionTestUtils.setField(donation, "id", UUID.randomUUID());

        request = new DonationRequest(
                donation, ngoOrg, new BigDecimal("10.00"), QuantityUnit.KG,
                DonationRequestStatus.APPROVED, "Please approve", null
        );
        ReflectionTestUtils.setField(request, "id", UUID.randomUUID());

        pickup = new Pickup(request, FIXED_NOW.plusHours(2), "12 St", "Dock 1");
        ReflectionTestUtils.setField(pickup, "id", UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Organisation createOrg(String name, OrganisationType type) {
        Organisation org = new Organisation(
                name, type, "Desc", name.toLowerCase().replace(" ", "") + "@ex.com",
                "1234567890", "REG-" + UUID.randomUUID().toString().substring(0, 6),
                "12 St", OrganisationVerificationStatus.VERIFIED
        );
        ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
        return org;
    }

    private User createUser(Organisation org, String email, UserRole role, UserStatus status) {
        User user = new User("Test", "User", email, "hash", "1234567890", role, status, org);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    private void authenticateAs(User user) {
        CustomUserDetails details = CustomUserDetails.fromUser(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    @Test
    @DisplayName("Resolves correct active recipients, deduplicates users, excludes admins/inactive, and covers all 11 events")
    void resolvesCorrectRecipientsAcrossAllWorkflowEvents() {
        User inactiveProvider = createUser(providerOrg, "inact@city.com", UserRole.ORGANIZATION_MEMBER, UserStatus.INACTIVE);
        User adminWithOrg = createUser(providerOrg, "admin@city.com", UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE);

        when(userRepository.findActiveOrganisationUsers(providerOrg.getId()))
                .thenReturn(List.of(providerUser, providerUser, inactiveProvider, adminWithOrg));
        when(userRepository.findActiveOrganisationUsers(ngoOrg.getId()))
                .thenReturn(List.of(ngoUser));
        when(notificationRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // 1-4 Donation Request events
        notificationService.notifyDonationRequestCreated(request);
        notificationService.notifyDonationRequestCancelled(request);
        notificationService.notifyDonationRequestApproved(request);
        notificationService.notifyDonationRequestRejected(request);

        // 5-10 Pickup events
        notificationService.notifyPickupScheduled(pickup);
        notificationService.notifyPickupConfirmed(pickup);
        notificationService.notifyPickupRescheduled(pickup);
        notificationService.notifyPickupStarted(pickup);
        notificationService.notifyPickupCancelled(pickup, providerOrg); // notifies NGO
        notificationService.notifyPickupCancelled(pickup, ngoOrg);      // notifies Provider
        notificationService.notifyPickupFailed(pickup, ngoOrg);         // notifies Provider

        // 11 Pickup Completed (both orgs)
        PickupVerificationToken token = new PickupVerificationToken(pickup, providerUser, "a".repeat(64), FIXED_NOW.plusMinutes(20));
        CollectionVerification verification = new CollectionVerification(pickup, token, ngoUser, ngoOrg, providerOrg, FIXED_NOW);
        notificationService.notifyPickupCompleted(verification);

        // 12-13 Organisation verification events
        notificationService.notifyOrganisationVerified(providerOrg);
        notificationService.notifyOrganisationRejected(ngoOrg);

        // 14 Donation cancelled event (deduplicated NGO org IDs)
        notificationService.notifyDonationCancelled(donation, List.of(ngoOrg.getId(), ngoOrg.getId()));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository, times(15)).saveAllAndFlush(captor.capture());

        List<NotificationType> emittedTypes = captor.getAllValues().stream()
                .flatMap(List::stream)
                .map(Notification::getType)
                .toList();

        assertTrue(emittedTypes.containsAll(List.of(NotificationType.values())));

        List<Notification> donationCancelledBatch = captor.getAllValues().get(14);
        assertEquals(1, donationCancelledBatch.size());
        assertEquals(NotificationType.DONATION_CANCELLED, donationCancelledBatch.get(0).getType());
        assertEquals(NotificationRelatedEntityType.DONATION, donationCancelledBatch.get(0).getRelatedEntityType());
        assertEquals(donation.getId(), donationCancelledBatch.get(0).getRelatedEntityId());

        // Verify last batch (PICKUP_COMPLETED) notifies 1 active provider user + 1 active NGO user = 2 (deduped, no admin/inactive)
        List<Notification> completedBatch = captor.getAllValues().get(11);
        assertEquals(2, completedBatch.size());
        assertTrue(completedBatch.stream().allMatch(n -> n.getType() == NotificationType.PICKUP_COMPLETED));
        assertTrue(completedBatch.stream().allMatch(n -> n.getRelatedEntityType() == NotificationRelatedEntityType.PICKUP));
        assertFalse(completedBatch.get(0).getMessage().contains("a".repeat(64)));
    }

    @Test
    @DisplayName("Organisation with zero active users skips notification persistence without failing business operation")
    void organisationWithNoActiveUsersDoesNotFail() {
        when(userRepository.findActiveOrganisationUsers(providerOrg.getId())).thenReturn(List.of());
        assertDoesNotThrow(() -> notificationService.notifyDonationRequestCreated(request));
        verify(notificationRepository, never()).saveAllAndFlush(any());
    }

    @Test
    @DisplayName("Inbox listing, filtering, unread count, idempotent mark-as-read, cross-user 404, and read-all work cleanly")
    void inboxOperationsEnforceOwnershipPaginationAndIdempotency() {
        authenticateAs(ngoUser);

        Notification unread = new Notification(
                ngoUser, NotificationType.PICKUP_CONFIRMED, "Confirmed", "Pickup confirmed",
                NotificationRelatedEntityType.PICKUP, pickup.getId()
        );
        ReflectionTestUtils.setField(unread, "id", UUID.randomUUID());

        when(userRepository.findById(ngoUser.getId())).thenReturn(Optional.of(ngoUser));
        when(notificationRepository.findByRecipientIdAndReadAtIsNull(eq(ngoUser.getId()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(unread)));
        when(notificationRepository.countByRecipientIdAndReadAtIsNull(ngoUser.getId())).thenReturn(3L);

        PagedResponse<NotificationResponse> unreadPage = notificationService.getMyNotifications(false, 0, 20);
        assertEquals(1, unreadPage.getContent().size());
        assertFalse(unreadPage.getContent().get(0).isRead());

        UnreadNotificationCountResponse countResp = notificationService.getMyUnreadCount();
        assertEquals(3L, countResp.getUnreadCount());

        assertThrows(IllegalArgumentException.class, () -> notificationService.getMyNotifications(null, -1, 20));
        assertThrows(IllegalArgumentException.class, () -> notificationService.getMyNotifications(null, 0, 51));

        // Mark as read sets Clock timestamp and is idempotent on second call
        when(notificationRepository.findByIdAndRecipientId(unread.getId(), ngoUser.getId()))
                .thenReturn(Optional.of(unread));
        when(notificationRepository.saveAndFlush(unread)).thenReturn(unread);

        NotificationResponse readFirst = notificationService.markAsRead(unread.getId());
        assertTrue(readFirst.isRead());
        assertEquals(FIXED_NOW, readFirst.getReadAt());

        NotificationResponse readSecond = notificationService.markAsRead(unread.getId());
        assertEquals(FIXED_NOW, readSecond.getReadAt());
        verify(notificationRepository, times(1)).saveAndFlush(unread);

        // Cross-user access -> 404 NotificationNotFoundException
        UUID foreignNotificationId = UUID.randomUUID();
        when(notificationRepository.findByIdAndRecipientId(foreignNotificationId, ngoUser.getId()))
                .thenReturn(Optional.empty());
        assertThrows(NotificationNotFoundException.class, () -> notificationService.markAsRead(foreignNotificationId));

        // Read-all delegates to DB bulk update for current user only
        when(notificationRepository.markAllUnreadAsReadByRecipientId(ngoUser.getId(), FIXED_NOW)).thenReturn(4);
        MarkAllReadResponse allRead = notificationService.markAllAsRead();
        assertEquals(4, allRead.getUpdatedCount());
    }

    @Test
    @DisplayName("Organisation verification & rejection notifications notify active organisation admins and members only")
    @SuppressWarnings("unchecked")
    void organisationVerificationNotificationsTargetEligibleOrgUsersOnly() {
        User ngoMember = createUser(ngoOrg, "member@hands.org", UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE);
        User lockedOrgUser = createUser(ngoOrg, "locked@hands.org", UserRole.ORGANIZATION_MEMBER, UserStatus.LOCKED);
        User platformAdmin = createUser(null, "admin@foodloop.org", UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE);

        ReflectionTestUtils.setField(ngoOrg, "reviewReason", "Verified by admin");
        when(userRepository.findActiveOrganisationUsers(ngoOrg.getId()))
                .thenReturn(List.of(ngoUser, ngoMember, lockedOrgUser, platformAdmin));
        when(notificationRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

        notificationService.notifyOrganisationVerified(ngoOrg);

        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAllAndFlush(captor.capture());
        List<Notification> saved = captor.getValue();
        assertEquals(2, saved.size());
        assertEquals(NotificationType.ORGANISATION_VERIFIED, saved.get(0).getType());
        assertEquals(NotificationRelatedEntityType.ORGANISATION, saved.get(0).getRelatedEntityType());
        assertEquals(ngoOrg.getId(), saved.get(0).getRelatedEntityId());

        // Rejection includes reason
        reset(notificationRepository);
        ReflectionTestUtils.setField(providerOrg, "reviewReason", "Incomplete food safety permit");
        when(userRepository.findActiveOrganisationUsers(providerOrg.getId())).thenReturn(List.of(providerUser));
        when(notificationRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

        notificationService.notifyOrganisationRejected(providerOrg);

        verify(notificationRepository).saveAllAndFlush(captor.capture());
        List<Notification> rejectedSaved = captor.getValue();
        assertEquals(1, rejectedSaved.size());
        assertEquals(NotificationType.ORGANISATION_REJECTED, rejectedSaved.get(0).getType());
        assertEquals(NotificationRelatedEntityType.ORGANISATION, rejectedSaved.get(0).getRelatedEntityType());
        assertTrue(rejectedSaved.get(0).getMessage().contains("Incomplete food safety permit"));
    }
}
