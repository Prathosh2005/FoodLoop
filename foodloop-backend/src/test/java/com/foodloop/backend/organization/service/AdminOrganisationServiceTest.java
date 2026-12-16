package com.foodloop.backend.organization.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.notification.service.NotificationService;
import com.foodloop.backend.organization.dto.AdminOrganisationDecisionNoteRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationDetailResponse;
import com.foodloop.backend.organization.dto.AdminOrganisationReasonRequest;
import com.foodloop.backend.organization.dto.AdminOrganisationSummaryResponse;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.exception.InvalidOrganisationOperationException;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminOrganisationServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-10T10:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);

    @Mock
    private OrganisationRepository organisationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    private AdminOrganisationService adminOrganisationService;
    private User activeAdmin;

    @BeforeEach
    void setUp() {
        adminOrganisationService = new AdminOrganisationService(
                organisationRepository,
                userRepository,
                notificationService,
                FIXED_CLOCK
        );

        activeAdmin = new User(
                "Alex",
                "Moderator",
                "admin@foodloop.org",
                "encoded-pw",
                "555-0000",
                UserRole.PLATFORM_ADMIN,
                UserStatus.ACTIVE,
                null
        );
        ReflectionTestUtils.setField(activeAdmin, "id", UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user) {
        CustomUserDetails details = CustomUserDetails.fromUser(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    private Organisation buildOrg(OrganisationType type, OrganisationVerificationStatus status) {
        Organisation org = new Organisation(
                type == OrganisationType.PROVIDER ? "Fresh Bakery" : "Hope Pantry",
                type,
                "Org description",
                type == OrganisationType.PROVIDER ? "bakery@test.org" : "pantry@test.org",
                "555-1234",
                type == OrganisationType.PROVIDER ? "PROV-001" : "NGO-001",
                "100 Main St",
                status
        );
        ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
        return org;
    }

    @Test
    @DisplayName("Active PLATFORM_ADMIN can list organisations with pagination, sorting, and inspect details")
    @SuppressWarnings("unchecked")
    void adminCanListAndInspectDetails() {
        authenticateAs(activeAdmin);
        when(userRepository.findById(activeAdmin.getId())).thenReturn(Optional.of(activeAdmin));

        Organisation pendingProvider = buildOrg(OrganisationType.PROVIDER, OrganisationVerificationStatus.PENDING);
        when(organisationRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(pendingProvider)));

        PagedResponse<AdminOrganisationSummaryResponse> page = adminOrganisationService.listOrganisations(
                OrganisationVerificationStatus.PENDING,
                OrganisationType.PROVIDER,
                "bakery",
                0,
                20,
                "createdAt",
                "DESC"
        );

        assertEquals(1, page.getContent().size());
        assertEquals(pendingProvider.getId(), page.getContent().get(0).getId());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(organisationRepository).findAll(any(Specification.class), pageableCaptor.capture());
        Pageable usedPageable = pageableCaptor.getValue();
        assertEquals(0, usedPageable.getPageNumber());
        assertEquals(20, usedPageable.getPageSize());
        assertEquals(Sort.Direction.DESC, usedPageable.getSort().getOrderFor("createdAt").getDirection());

        // Sorting/pagination validation guards
        assertThrows(IllegalArgumentException.class, () ->
                adminOrganisationService.listOrganisations(null, null, null, -1, 20, "createdAt", "DESC"));
        assertThrows(IllegalArgumentException.class, () ->
                adminOrganisationService.listOrganisations(null, null, null, 0, 51, "createdAt", "DESC"));
        assertThrows(IllegalArgumentException.class, () ->
                adminOrganisationService.listOrganisations(null, null, null, 0, 20, "id", "DESC"));
        assertThrows(IllegalArgumentException.class, () ->
                adminOrganisationService.listOrganisations(null, null, null, 0, 20, "name", "SIDEWAYS"));

        // Detail lookup
        when(organisationRepository.findByIdWithReviewer(pendingProvider.getId())).thenReturn(Optional.of(pendingProvider));
        AdminOrganisationDetailResponse detail = adminOrganisationService.getOrganisationDetail(pendingProvider.getId());
        assertEquals(pendingProvider.getRegistrationNumber(), detail.getRegistrationNumber());

        UUID missingId = UUID.randomUUID();
        when(organisationRepository.findByIdWithReviewer(missingId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> adminOrganisationService.getOrganisationDetail(missingId));
    }

    @Test
    @DisplayName("Active PLATFORM_ADMIN can approve PENDING Provider and PENDING NGO with Clock & notifications")
    void adminCanApprovePendingProviderAndNgo() {
        authenticateAs(activeAdmin);
        when(userRepository.findById(activeAdmin.getId())).thenReturn(Optional.of(activeAdmin));

        for (OrganisationType type : List.of(OrganisationType.PROVIDER, OrganisationType.NGO)) {
            Organisation pending = buildOrg(type, OrganisationVerificationStatus.PENDING);
            when(organisationRepository.findById(pending.getId())).thenReturn(Optional.of(pending));
            when(organisationRepository.saveAndFlush(pending)).thenReturn(pending);

            AdminOrganisationDetailResponse response = adminOrganisationService.approveOrganisation(
                    pending.getId(),
                    new AdminOrganisationDecisionNoteRequest("Verified documents")
            );

            assertEquals(OrganisationVerificationStatus.VERIFIED, response.getVerificationStatus());
            assertEquals(FIXED_NOW, response.getVerifiedAt());
            assertEquals(FIXED_NOW, response.getReviewedAt());
            assertEquals(activeAdmin.getId(), response.getReviewedByUserId());
            assertEquals("Alex Moderator", response.getReviewedByName());
            assertEquals("admin@foodloop.org", response.getReviewedByEmail());
            assertEquals("Verified documents", response.getReviewReason());
            verify(notificationService).notifyOrganisationVerified(pending);
        }
    }

    @Test
    @DisplayName("Active PLATFORM_ADMIN can reject PENDING organisation with mandatory reason and notify org")
    void adminCanRejectPendingOrganisation() {
        authenticateAs(activeAdmin);
        when(userRepository.findById(activeAdmin.getId())).thenReturn(Optional.of(activeAdmin));

        Organisation pending = buildOrg(OrganisationType.NGO, OrganisationVerificationStatus.PENDING);
        when(organisationRepository.findById(pending.getId())).thenReturn(Optional.of(pending));
        when(organisationRepository.saveAndFlush(pending)).thenReturn(pending);

        AdminOrganisationDetailResponse response = adminOrganisationService.rejectOrganisation(
                pending.getId(),
                new AdminOrganisationReasonRequest("  Registration number did not match registry  ")
        );

        assertEquals(OrganisationVerificationStatus.REJECTED, response.getVerificationStatus());
        assertNull(response.getVerifiedAt());
        assertEquals(FIXED_NOW, response.getReviewedAt());
        assertEquals("Registration number did not match registry", response.getReviewReason());
        verify(notificationService).notifyOrganisationRejected(pending);
    }

    @Test
    @DisplayName("Invalid status transitions and concurrent @Version conflict fail cleanly")
    void invalidTransitionsAndOptimisticLockHandledSafely() {
        authenticateAs(activeAdmin);
        when(userRepository.findById(activeAdmin.getId())).thenReturn(Optional.of(activeAdmin));

        Organisation verified = buildOrg(OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(verified.getId())).thenReturn(Optional.of(verified));

        assertThrows(InvalidOrganisationOperationException.class, () ->
                adminOrganisationService.rejectOrganisation(verified.getId(), new AdminOrganisationReasonRequest("Too late")));
        verify(notificationService, never()).notifyOrganisationRejected(any());

        Organisation pending = buildOrg(OrganisationType.NGO, OrganisationVerificationStatus.PENDING);
        when(organisationRepository.findById(pending.getId())).thenReturn(Optional.of(pending));
        when(organisationRepository.saveAndFlush(pending))
                .thenThrow(new OptimisticLockingFailureException("Concurrent modification"));

        assertThrows(OptimisticLockingFailureException.class, () ->
                adminOrganisationService.approveOrganisation(pending.getId(), null));
        verify(notificationService, never()).notifyOrganisationVerified(pending);
    }

    @Test
    @DisplayName("Unauthenticated, non-admin, INACTIVE, and LOCKED admin accounts are denied by DB validation")
    void authorizationAndAccountStateEnforcement() {
        assertThrows(AuthenticationCredentialsNotFoundException.class, () ->
                adminOrganisationService.listOrganisations(null, null, null, 0, 20, "createdAt", "DESC"));

        // Non-admin user
        Organisation org = buildOrg(OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED);
        User orgAdmin = new User("Org", "Admin", "org@test.org", "pw", "123", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, org);
        ReflectionTestUtils.setField(orgAdmin, "id", UUID.randomUUID());
        authenticateAs(orgAdmin);
        when(userRepository.findById(orgAdmin.getId())).thenReturn(Optional.of(orgAdmin));
        assertThrows(AccessDeniedException.class, () ->
                adminOrganisationService.approveOrganisation(org.getId(), null));

        // Admin locked in DB despite active JWT principal
        CustomUserDetails activeClaim = new CustomUserDetails(
                activeAdmin.getId(),
                activeAdmin.getEmail(),
                "pw",
                UserRole.PLATFORM_ADMIN,
                UserStatus.ACTIVE,
                null,
                null,
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(activeClaim, null, activeClaim.getAuthorities())
        );

        User lockedInDb = new User("Alex", "Mod", "admin@foodloop.org", "pw", "555", UserRole.PLATFORM_ADMIN, UserStatus.LOCKED, null);
        ReflectionTestUtils.setField(lockedInDb, "id", activeAdmin.getId());
        when(userRepository.findById(activeAdmin.getId())).thenReturn(Optional.of(lockedInDb));
        assertThrows(LockedException.class, () ->
                adminOrganisationService.getOrganisationDetail(org.getId()));

        User inactiveInDb = new User("Alex", "Mod", "admin@foodloop.org", "pw", "555", UserRole.PLATFORM_ADMIN, UserStatus.INACTIVE, null);
        ReflectionTestUtils.setField(inactiveInDb, "id", activeAdmin.getId());
        when(userRepository.findById(activeAdmin.getId())).thenReturn(Optional.of(inactiveInDb));
        assertThrows(DisabledException.class, () ->
                adminOrganisationService.getOrganisationDetail(org.getId()));
    }
}
