package com.foodloop.backend.notification.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.notification.dto.MarkAllReadResponse;
import com.foodloop.backend.notification.dto.NotificationResponse;
import com.foodloop.backend.notification.dto.UnreadNotificationCountResponse;
import com.foodloop.backend.notification.entity.Notification;
import com.foodloop.backend.notification.entity.NotificationRelatedEntityType;
import com.foodloop.backend.notification.entity.NotificationType;
import com.foodloop.backend.notification.exception.NotificationNotFoundException;
import com.foodloop.backend.notification.repository.NotificationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import com.foodloop.backend.verification.entity.CollectionVerification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service managing synchronous, transactionally consistent in-app notifications
 * for workflow events and user notification inbox operations.
 */
@Service
public class NotificationService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository) {
        this(notificationRepository, userRepository, Clock.systemDefaultZone());
    }

    @Autowired
    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /**
     * Retrieves paginated notifications belonging strictly to the authenticated active user.
     */
    @Transactional(readOnly = true)
    public PagedResponse<NotificationResponse> getMyNotifications(Boolean read, int page, int size) {
        User currentUser = resolveAuthenticatedActiveUser();
        Pageable pageable = createPageable(page, size);

        Page<Notification> pageData;
        if (Boolean.TRUE.equals(read)) {
            pageData = notificationRepository.findByRecipientIdAndReadAtIsNotNull(currentUser.getId(), pageable);
        } else if (Boolean.FALSE.equals(read)) {
            pageData = notificationRepository.findByRecipientIdAndReadAtIsNull(currentUser.getId(), pageable);
        } else {
            pageData = notificationRepository.findByRecipientId(currentUser.getId(), pageable);
        }

        return PagedResponse.fromPage(pageData.map(NotificationResponse::fromEntity));
    }

    /**
     * Retrieves the unread notification count for the authenticated active user.
     */
    @Transactional(readOnly = true)
    public UnreadNotificationCountResponse getMyUnreadCount() {
        User currentUser = resolveAuthenticatedActiveUser();
        long unreadCount = notificationRepository.countByRecipientIdAndReadAtIsNull(currentUser.getId());
        return new UnreadNotificationCountResponse(unreadCount);
    }

    /**
     * Idempotently marks a single notification owned by the authenticated user as read.
     * Returns 404 when not found or owned by another user.
     */
    @Transactional
    public NotificationResponse markAsRead(UUID notificationId) {
        if (notificationId == null) {
            throw new IllegalArgumentException("Notification ID cannot be null");
        }
        User currentUser = resolveAuthenticatedActiveUser();
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, currentUser.getId())
                .orElseThrow(() -> new NotificationNotFoundException(notificationId));

        if (notification.markAsRead(LocalDateTime.now(clock))) {
            notification = notificationRepository.saveAndFlush(notification);
        }
        return NotificationResponse.fromEntity(notification);
    }

    /**
     * Marks all unread notifications belonging to the authenticated user as read in one update.
     */
    @Transactional
    public MarkAllReadResponse markAllAsRead() {
        User currentUser = resolveAuthenticatedActiveUser();
        int updated = notificationRepository.markAllUnreadAsReadByRecipientId(
                currentUser.getId(),
                LocalDateTime.now(clock)
        );
        return new MarkAllReadResponse(updated);
    }

    // --- Transactional Domain Event Notifications (participate in caller transaction) ---

    /**
     * Notifies all affected NGO organisations whose open requests were cancelled because
     * the provider cancelled the parent donation. Deduplicates both organisation IDs and
     * active recipient users within one transaction.
     */
    @Transactional
    public void notifyDonationCancelled(FoodDonation donation, Collection<UUID> affectedNgoOrganisationIds) {
        if (donation == null || donation.getId() == null
                || affectedNgoOrganisationIds == null || affectedNgoOrganisationIds.isEmpty()) {
            return;
        }
        String providerName = safeName(donation.getProviderOrganisation(), "The provider");
        String title = "Donation Cancelled";
        String message = truncate(
                providerName + " cancelled \"" + donation.getTitle()
                        + "\". Your open request for this donation has been cancelled."
        );
        LinkedHashSet<UUID> deduplicatedOrgIds = new LinkedHashSet<>(affectedNgoOrganisationIds);
        persistForOrganisations(
                deduplicatedOrgIds,
                NotificationType.DONATION_CANCELLED,
                title,
                message,
                NotificationRelatedEntityType.DONATION,
                donation.getId()
        );
    }

    @Transactional
    public void notifyDonationRequestCreated(DonationRequest request) {
        if (request == null || request.getFoodDonation() == null) {
            return;
        }
        FoodDonation donation = request.getFoodDonation();
        Organisation providerOrg = donation.getProviderOrganisation();
        String ngoName = safeName(request.getNgoOrganisation(), "An NGO");
        String title = "New Donation Request";
        String message = truncate(
                ngoName + " requested " + request.getRequestedQuantity() + " " + request.getQuantityUnit()
                        + " of \"" + donation.getTitle() + "\"."
        );
        persistForOrganisations(
                providerOrg != null ? List.of(providerOrg.getId()) : List.of(),
                NotificationType.DONATION_REQUEST_CREATED,
                title,
                message,
                NotificationRelatedEntityType.DONATION_REQUEST,
                request.getId()
        );
    }

    @Transactional
    public void notifyDonationRequestApproved(DonationRequest request) {
        if (request == null || request.getFoodDonation() == null) {
            return;
        }
        FoodDonation donation = request.getFoodDonation();
        Organisation ngoOrg = request.getNgoOrganisation();
        String providerName = safeName(donation.getProviderOrganisation(), "The provider");
        String title = "Donation Request Approved";
        String message = truncate(
                providerName + " approved your request for " + request.getRequestedQuantity()
                        + " " + request.getQuantityUnit() + " of \"" + donation.getTitle() + "\"."
        );
        persistForOrganisations(
                ngoOrg != null ? List.of(ngoOrg.getId()) : List.of(),
                NotificationType.DONATION_REQUEST_APPROVED,
                title,
                message,
                NotificationRelatedEntityType.DONATION_REQUEST,
                request.getId()
        );
    }

    @Transactional
    public void notifyDonationRequestRejected(DonationRequest request) {
        if (request == null || request.getFoodDonation() == null) {
            return;
        }
        FoodDonation donation = request.getFoodDonation();
        Organisation ngoOrg = request.getNgoOrganisation();
        String providerName = safeName(donation.getProviderOrganisation(), "The provider");
        String title = "Donation Request Rejected";
        String message = truncate(
                providerName + " rejected your request for \"" + donation.getTitle() + "\"."
        );
        persistForOrganisations(
                ngoOrg != null ? List.of(ngoOrg.getId()) : List.of(),
                NotificationType.DONATION_REQUEST_REJECTED,
                title,
                message,
                NotificationRelatedEntityType.DONATION_REQUEST,
                request.getId()
        );
    }

    @Transactional
    public void notifyDonationRequestCancelled(DonationRequest request) {
        if (request == null || request.getFoodDonation() == null) {
            return;
        }
        FoodDonation donation = request.getFoodDonation();
        Organisation providerOrg = donation.getProviderOrganisation();
        String ngoName = safeName(request.getNgoOrganisation(), "An NGO");
        String title = "Donation Request Cancelled";
        String message = truncate(
                ngoName + " cancelled its pending request for \"" + donation.getTitle() + "\"."
        );
        persistForOrganisations(
                providerOrg != null ? List.of(providerOrg.getId()) : List.of(),
                NotificationType.DONATION_REQUEST_CANCELLED,
                title,
                message,
                NotificationRelatedEntityType.DONATION_REQUEST,
                request.getId()
        );
    }

    @Transactional
    public void notifyPickupScheduled(Pickup pickup) {
        if (!hasValidPickupHierarchy(pickup)) {
            return;
        }
        DonationRequest request = pickup.getDonationRequest();
        FoodDonation donation = request.getFoodDonation();
        Organisation providerOrg = donation.getProviderOrganisation();
        String ngoName = safeName(request.getNgoOrganisation(), "The NGO");
        String title = "Pickup Scheduled";
        String message = truncate(
                ngoName + " scheduled pickup for \"" + donation.getTitle()
                        + "\" at " + pickup.getScheduledPickupAt() + "."
        );
        persistForOrganisations(
                providerOrg != null ? List.of(providerOrg.getId()) : List.of(),
                NotificationType.PICKUP_SCHEDULED,
                title,
                message,
                NotificationRelatedEntityType.PICKUP,
                pickup.getId()
        );
    }

    @Transactional
    public void notifyPickupConfirmed(Pickup pickup) {
        if (!hasValidPickupHierarchy(pickup)) {
            return;
        }
        DonationRequest request = pickup.getDonationRequest();
        FoodDonation donation = request.getFoodDonation();
        Organisation ngoOrg = request.getNgoOrganisation();
        String providerName = safeName(donation.getProviderOrganisation(), "The provider");
        String title = "Pickup Confirmed";
        String message = truncate(
                providerName + " confirmed pickup for \"" + donation.getTitle()
                        + "\" at " + pickup.getScheduledPickupAt() + "."
        );
        persistForOrganisations(
                ngoOrg != null ? List.of(ngoOrg.getId()) : List.of(),
                NotificationType.PICKUP_CONFIRMED,
                title,
                message,
                NotificationRelatedEntityType.PICKUP,
                pickup.getId()
        );
    }

    @Transactional
    public void notifyPickupRescheduled(Pickup pickup) {
        if (!hasValidPickupHierarchy(pickup)) {
            return;
        }
        DonationRequest request = pickup.getDonationRequest();
        FoodDonation donation = request.getFoodDonation();
        Organisation providerOrg = donation.getProviderOrganisation();
        String ngoName = safeName(request.getNgoOrganisation(), "The NGO");
        String title = "Pickup Rescheduled";
        String message = truncate(
                ngoName + " rescheduled pickup for \"" + donation.getTitle()
                        + "\" to " + pickup.getScheduledPickupAt() + ". Reconfirmation required."
        );
        persistForOrganisations(
                providerOrg != null ? List.of(providerOrg.getId()) : List.of(),
                NotificationType.PICKUP_RESCHEDULED,
                title,
                message,
                NotificationRelatedEntityType.PICKUP,
                pickup.getId()
        );
    }

    @Transactional
    public void notifyPickupStarted(Pickup pickup) {
        if (!hasValidPickupHierarchy(pickup)) {
            return;
        }
        DonationRequest request = pickup.getDonationRequest();
        FoodDonation donation = request.getFoodDonation();
        Organisation providerOrg = donation.getProviderOrganisation();
        String ngoName = safeName(request.getNgoOrganisation(), "The NGO");
        String title = "Pickup Started";
        String message = truncate(
                ngoName + " started pickup for \"" + donation.getTitle() + "\"."
        );
        persistForOrganisations(
                providerOrg != null ? List.of(providerOrg.getId()) : List.of(),
                NotificationType.PICKUP_STARTED,
                title,
                message,
                NotificationRelatedEntityType.PICKUP,
                pickup.getId()
        );
    }

    @Transactional
    public void notifyPickupCancelled(Pickup pickup, Organisation actingOrganisation) {
        if (!hasValidPickupHierarchy(pickup) || actingOrganisation == null) {
            return;
        }
        Organisation counterparty = resolveCounterpartyOrganisation(pickup, actingOrganisation);
        if (counterparty == null) {
            return;
        }
        FoodDonation donation = pickup.getDonationRequest().getFoodDonation();
        String actorName = safeName(actingOrganisation, "The counterparty");
        String title = "Pickup Cancelled";
        String message = truncate(
                actorName + " cancelled pickup for \"" + donation.getTitle() + "\"."
        );
        persistForOrganisations(
                List.of(counterparty.getId()),
                NotificationType.PICKUP_CANCELLED,
                title,
                message,
                NotificationRelatedEntityType.PICKUP,
                pickup.getId()
        );
    }

    @Transactional
    public void notifyPickupFailed(Pickup pickup, Organisation actingOrganisation) {
        if (!hasValidPickupHierarchy(pickup) || actingOrganisation == null) {
            return;
        }
        Organisation counterparty = resolveCounterpartyOrganisation(pickup, actingOrganisation);
        if (counterparty == null) {
            return;
        }
        FoodDonation donation = pickup.getDonationRequest().getFoodDonation();
        String actorName = safeName(actingOrganisation, "The counterparty");
        String title = "Pickup Failed";
        String message = truncate(
                actorName + " marked pickup for \"" + donation.getTitle() + "\" as failed."
        );
        persistForOrganisations(
                List.of(counterparty.getId()),
                NotificationType.PICKUP_FAILED,
                title,
                message,
                NotificationRelatedEntityType.PICKUP,
                pickup.getId()
        );
    }

    @Transactional
    public void notifyPickupCompleted(CollectionVerification verification) {
        if (verification == null || verification.getPickup() == null) {
            return;
        }
        Pickup pickup = verification.getPickup();
        DonationRequest request = pickup.getDonationRequest();
        FoodDonation donation = request != null ? request.getFoodDonation() : null;
        String donationTitle = donation != null ? donation.getTitle() : "surplus donation";

        List<UUID> targetOrgIds = new ArrayList<>(2);
        if (verification.getProviderOrganisation() != null) {
            targetOrgIds.add(verification.getProviderOrganisation().getId());
        }
        if (verification.getNgoOrganisation() != null) {
            targetOrgIds.add(verification.getNgoOrganisation().getId());
        }

        String title = "Pickup Collection Verified";
        String message = truncate(
                "Collection of \"" + donationTitle + "\" has been verified and completed."
        );
        persistForOrganisations(
                targetOrgIds,
                NotificationType.PICKUP_COMPLETED,
                title,
                message,
                NotificationRelatedEntityType.PICKUP,
                pickup.getId()
        );
    }

    @Transactional
    public void notifyOrganisationVerified(Organisation organisation) {
        if (organisation == null || organisation.getId() == null) {
            return;
        }
        String orgName = safeName(organisation, "Your organisation");
        String title = "Organisation Verified";
        String message = truncate(
                "Your organisation \"" + orgName
                        + "\" has been verified and is now eligible to participate in FoodLoop operations."
        );
        persistForOrganisations(
                List.of(organisation.getId()),
                NotificationType.ORGANISATION_VERIFIED,
                title,
                message,
                NotificationRelatedEntityType.ORGANISATION,
                organisation.getId()
        );
    }

    @Transactional
    public void notifyOrganisationRejected(Organisation organisation) {
        if (organisation == null || organisation.getId() == null) {
            return;
        }
        String orgName = safeName(organisation, "Your organisation");
        String reason = organisation.getReviewReason();
        String title = "Organisation Verification Rejected";
        String baseMessage = "Verification for organisation \"" + orgName + "\" was rejected.";
        String message = truncate(
                (reason != null && !reason.isBlank())
                        ? baseMessage + " Reason: " + reason.trim()
                        : baseMessage
        );
        persistForOrganisations(
                List.of(organisation.getId()),
                NotificationType.ORGANISATION_REJECTED,
                title,
                message,
                NotificationRelatedEntityType.ORGANISATION,
                organisation.getId()
        );
    }

    private void persistForOrganisations(
            Collection<UUID> organisationIds,
            NotificationType type,
            String title,
            String message,
            NotificationRelatedEntityType relatedEntityType,
            UUID relatedEntityId
    ) {
        if (organisationIds == null || organisationIds.isEmpty()) {
            return;
        }

        Map<UUID, User> deduplicatedRecipients = new LinkedHashMap<>();
        for (UUID orgId : organisationIds) {
            if (orgId == null) {
                continue;
            }
            List<User> activeUsers = userRepository.findActiveOrganisationUsers(orgId);
            if (activeUsers == null) {
                continue;
            }
            for (User user : activeUsers) {
                if (isEligibleRecipient(user)) {
                    deduplicatedRecipients.putIfAbsent(user.getId(), user);
                }
            }
        }

        if (deduplicatedRecipients.isEmpty()) {
            return;
        }

        List<Notification> batch = new ArrayList<>(deduplicatedRecipients.size());
        for (User recipient : deduplicatedRecipients.values()) {
            batch.add(new Notification(recipient, type, title, message, relatedEntityType, relatedEntityId));
        }
        notificationRepository.saveAllAndFlush(batch);
    }

    private boolean isEligibleRecipient(User user) {
        return user != null
                && user.getId() != null
                && user.getStatus() == UserStatus.ACTIVE
                && user.getRole() != UserRole.PLATFORM_ADMIN
                && user.getOrganization() != null;
    }

    private boolean hasValidPickupHierarchy(Pickup pickup) {
        return pickup != null
                && pickup.getDonationRequest() != null
                && pickup.getDonationRequest().getFoodDonation() != null;
    }

    private Organisation resolveCounterpartyOrganisation(Pickup pickup, Organisation actingOrganisation) {
        DonationRequest request = pickup.getDonationRequest();
        Organisation providerOrg = request.getFoodDonation().getProviderOrganisation();
        Organisation ngoOrg = request.getNgoOrganisation();

        if (providerOrg != null && providerOrg.getId().equals(actingOrganisation.getId())) {
            return ngoOrg;
        }
        if (ngoOrg != null && ngoOrg.getId().equals(actingOrganisation.getId())) {
            return providerOrg;
        }
        return null;
    }

    private String safeName(Organisation org, String fallback) {
        return (org != null && org.getName() != null && !org.getName().isBlank()) ? org.getName() : fallback;
    }

    private String truncate(String text) {
        if (text == null || text.length() <= 500) {
            return text;
        }
        return text.substring(0, 497) + "...";
    }

    private User resolveAuthenticatedActiveUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized: Authentication required");
        }

        if (!userDetails.isAccountNonLocked()) {
            throw new LockedException("User account is locked");
        }
        if (!userDetails.isEnabled()) {
            throw new DisabledException("User account is inactive");
        }

        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userDetails.getId()));

        if (user.getStatus() == UserStatus.LOCKED) {
            throw new LockedException("User account is locked");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("User account is inactive");
        }

        return user;
    }

    private Pageable createPageable(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return PageRequest.of(
                page,
                size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        );
    }
}
