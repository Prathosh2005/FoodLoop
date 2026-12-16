package com.foodloop.backend.request.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.DuplicateResourceException;
import com.foodloop.backend.common.response.PagedResponse;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.request.dto.CreateDonationRequest;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.dto.DonationRequestSummaryResponse;
import com.foodloop.backend.request.dto.RejectDonationRequest;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.DonationRequestNotFoundException;
import com.foodloop.backend.request.exception.InsufficientDonationQuantityException;
import com.foodloop.backend.request.exception.InvalidDonationRequestException;
import com.foodloop.backend.request.repository.DonationRequestRepository;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DonationRequestServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-07T12:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDateTime FIXED_NOW = LocalDateTime.now(FIXED_CLOCK);

    @Mock
    private DonationRequestRepository donationRequestRepository;

    @Mock
    private FoodDonationRepository foodDonationRepository;

    @Mock
    private OrganisationRepository organisationRepository;

    private OrganisationVerificationService organisationVerificationService;
    private DonationRequestService donationRequestService;

    private UUID providerOrgId;
    private UUID ngoOrgId;
    private Organisation verifiedProviderOrg;
    private Organisation verifiedNgoOrg;

    @BeforeEach
    void setUp() {
        organisationVerificationService = new OrganisationVerificationService(organisationRepository);
        donationRequestService = new DonationRequestService(
                donationRequestRepository,
                foodDonationRepository,
                organisationRepository,
                organisationVerificationService,
                FIXED_CLOCK
        );

        providerOrgId = UUID.randomUUID();
        verifiedProviderOrg = createOrg(
                providerOrgId, "City Bakery", OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED
        );

        ngoOrgId = UUID.randomUUID();
        verifiedNgoOrg = createOrg(
                ngoOrgId, "Helping Hands NGO", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Organisation createOrg(
            UUID id,
            String name,
            OrganisationType type,
            OrganisationVerificationStatus verificationStatus
    ) {
        Organisation org = new Organisation(
                name, type, "Desc", name.toLowerCase().replace(" ", "") + "@example.com",
                "1234567890", "REG-" + id.toString().substring(0, 8), "123 St", verificationStatus
        );
        ReflectionTestUtils.setField(org, "id", id);
        return org;
    }

    private void authenticateAs(
            UUID orgId,
            UserRole role,
            UserStatus userStatus,
            OrganisationVerificationStatus orgStatus
    ) {
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(),
                "user@example.com",
                "pwd",
                role,
                userStatus,
                orgId,
                orgId != null ? "Org" : null,
                orgStatus,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                details, null, details.getAuthorities()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private FoodDonation createDonation(
            UUID donationId,
            Organisation provider,
            DonationStatus status,
            BigDecimal quantity,
            LocalDateTime availableUntil
    ) {
        FoodDonation donation = new FoodDonation(
                "Fresh Sourdough Loaves",
                "Unsold loaves",
                FoodCategory.BAKERY,
                quantity,
                QuantityUnit.KG,
                FIXED_NOW.minusHours(1),
                availableUntil,
                "Dry place",
                "Gluten",
                true,
                "123 Bakery Lane",
                status,
                provider
        );
        ReflectionTestUtils.setField(donation, "id", donationId);
        return donation;
    }

    private DonationRequest createRequestEntity(
            UUID requestId,
            FoodDonation donation,
            Organisation ngo,
            BigDecimal quantity,
            DonationRequestStatus status
    ) {
        DonationRequest req = new DonationRequest(
                donation, ngo, quantity, donation.getQuantityUnit(), status, "Need for kitchen", null
        );
        ReflectionTestUtils.setField(req, "id", requestId);
        return req;
    }

    // --- NGO Tests ---

    @Test
    @DisplayName("Verified NGO should submit request in PENDING status")
    void verifiedNgoShouldSubmitRequest() {
        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );

        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.existsByFoodDonationIdAndNgoOrganisationIdAndStatusIn(
                eq(donationId), eq(ngoOrgId), anyCollection()
        )).thenReturn(false);
        when(donationRequestRepository.save(any(DonationRequest.class))).thenAnswer(inv -> {
            DonationRequest saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        CreateDonationRequest payload = new CreateDonationRequest(
                new BigDecimal("15.00"), "We can collect this donation for our community kitchen."
        );
        DonationRequestResponse response = donationRequestService.submitDonationRequest(donationId, payload);

        assertNotNull(response.getId());
        assertEquals(DonationRequestStatus.PENDING, response.getStatus());
        assertEquals(new BigDecimal("15.00"), response.getRequestedQuantity());
        assertEquals(QuantityUnit.KG, response.getQuantityUnit());
        assertEquals(ngoOrgId, response.getNgoOrganisationId());
        verify(foodDonationRepository).findByIdForUpdate(donationId);
    }

    @Test
    @DisplayName("Should reject PROVIDER, unverified NGO, INACTIVE, LOCKED, PLATFORM_ADMIN, and unauthenticated users")
    void shouldEnforceSecurityOnNgoRequestSubmission() {
        UUID donationId = UUID.randomUUID();
        CreateDonationRequest payload = new CreateDonationRequest(new BigDecimal("5.00"), "msg");

        // Unauthenticated
        SecurityContextHolder.clearContext();
        assertThrows(AuthenticationCredentialsNotFoundException.class,
                () -> donationRequestService.submitDonationRequest(donationId, payload));

        // LOCKED
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED, OrganisationVerificationStatus.VERIFIED);
        assertThrows(LockedException.class,
                () -> donationRequestService.submitDonationRequest(donationId, payload));

        // INACTIVE
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.INACTIVE, OrganisationVerificationStatus.VERIFIED);
        assertThrows(DisabledException.class,
                () -> donationRequestService.submitDonationRequest(donationId, payload));

        // PLATFORM_ADMIN
        authenticateAs(ngoOrgId, UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        assertThrows(AccessDeniedException.class,
                () -> donationRequestService.submitDonationRequest(donationId, payload));

        // PROVIDER trying NGO endpoint
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        assertThrows(AccessDeniedException.class,
                () -> donationRequestService.submitDonationRequest(donationId, payload));

        // Unverified NGO
        for (OrganisationVerificationStatus status : List.of(
                OrganisationVerificationStatus.PENDING,
                OrganisationVerificationStatus.REJECTED,
                OrganisationVerificationStatus.SUSPENDED
        )) {
            UUID unverifiedNgoId = UUID.randomUUID();
            Organisation unverifiedNgo = createOrg(unverifiedNgoId, "Pending NGO", OrganisationType.NGO, status);
            authenticateAs(unverifiedNgoId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, status);
            when(organisationRepository.findById(unverifiedNgoId)).thenReturn(Optional.of(unverifiedNgo));
            assertThrows(AccessDeniedException.class,
                    () -> donationRequestService.submitDonationRequest(donationId, payload));
        }

        verify(donationRequestRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject requests for unavailable, expired, unverified-provider, invalid quantity, incompatible unit, or duplicate active requests")
    void shouldRejectInvalidDonationRequestSubmissions() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID donationId = UUID.randomUUID();
        CreateDonationRequest validPayload = new CreateDonationRequest(new BigDecimal("5.00"), "msg");

        // Unavailable status (FULLY_RESERVED / CANCELLED / COMPLETED)
        for (DonationStatus status : List.of(
                DonationStatus.FULLY_RESERVED, DonationStatus.CANCELLED, DonationStatus.COMPLETED
        )) {
            FoodDonation unavailable = createDonation(
                    donationId, verifiedProviderOrg, status, new BigDecimal("10.00"), FIXED_NOW.plusHours(4)
            );
            when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(unavailable));
            assertThrows(InvalidDonationRequestException.class,
                    () -> donationRequestService.submitDonationRequest(donationId, validPayload));
        }

        // DRAFT -> 404
        FoodDonation draft = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.DRAFT, new BigDecimal("10.00"), FIXED_NOW.plusHours(4)
        );
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(draft));
        assertThrows(FoodDonationNotFoundException.class,
                () -> donationRequestService.submitDonationRequest(donationId, validPayload));

        // Expired -> 400
        FoodDonation expired = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("10.00"), FIXED_NOW.minusMinutes(1)
        );
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(expired));
        assertThrows(InvalidDonationRequestException.class,
                () -> donationRequestService.submitDonationRequest(donationId, validPayload));

        // Available valid donation for quantity, unit, duplicate checks
        FoodDonation available = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("10.00"), FIXED_NOW.plusHours(4)
        );
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(available));

        // Zero / negative / exceeds total
        assertThrows(InvalidDonationRequestException.class,
                () -> donationRequestService.submitDonationRequest(donationId, new CreateDonationRequest(BigDecimal.ZERO, "msg")));
        assertThrows(InvalidDonationRequestException.class,
                () -> donationRequestService.submitDonationRequest(donationId, new CreateDonationRequest(new BigDecimal("-2.00"), "msg")));
        assertThrows(InvalidDonationRequestException.class,
                () -> donationRequestService.submitDonationRequest(donationId, new CreateDonationRequest(new BigDecimal("10.01"), "msg")));

        // Incompatible unit
        assertThrows(InvalidDonationRequestException.class,
                () -> donationRequestService.submitDonationRequest(
                        donationId, new CreateDonationRequest(new BigDecimal("5.00"), QuantityUnit.LITRE, "msg")));

        // Duplicate active request
        when(donationRequestRepository.existsByFoodDonationIdAndNgoOrganisationIdAndStatusIn(
                eq(donationId), eq(ngoOrgId), anyCollection()
        )).thenReturn(true);
        assertThrows(DuplicateResourceException.class,
                () -> donationRequestService.submitDonationRequest(donationId, validPayload));

        verify(donationRequestRepository, never()).save(any());
    }

    @Test
    @DisplayName("NGO should view only its own requests and receive 404 for another NGO's request")
    void ngoShouldViewOwnRequestsOnly() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));

        FoodDonation donation = createDonation(
                UUID.randomUUID(), verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("10.00"), FIXED_NOW.plusHours(4)
        );
        UUID reqId = UUID.randomUUID();
        DonationRequest req = createRequestEntity(reqId, donation, verifiedNgoOrg, new BigDecimal("5.00"), DonationRequestStatus.PENDING);

        when(donationRequestRepository.findByNgoOrganisationId(eq(ngoOrgId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(req)));
        PagedResponse<DonationRequestSummaryResponse> list = donationRequestService.getMyRequests(null, 0, 10);
        assertEquals(1, list.getContent().size());
        assertEquals(reqId, list.getContent().get(0).getId());

        when(donationRequestRepository.findByIdAndNgoOrganisationIdWithDetails(reqId, ngoOrgId))
                .thenReturn(Optional.of(req));
        DonationRequestResponse detail = donationRequestService.getMyRequestById(reqId);
        assertEquals(reqId, detail.getId());

        UUID otherReqId = UUID.randomUUID();
        when(donationRequestRepository.findByIdAndNgoOrganisationIdWithDetails(otherReqId, ngoOrgId))
                .thenReturn(Optional.empty());
        assertThrows(DonationRequestNotFoundException.class, () -> donationRequestService.getMyRequestById(otherReqId));
    }

    @Test
    @DisplayName("NGO can cancel its PENDING request, but cannot cancel APPROVED or REJECTED requests")
    void ngoCancelRequestRules() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));

        FoodDonation donation = createDonation(
                UUID.randomUUID(), verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("10.00"), FIXED_NOW.plusHours(4)
        );

        UUID pendingId = UUID.randomUUID();
        DonationRequest pending = createRequestEntity(pendingId, donation, verifiedNgoOrg, new BigDecimal("5.00"), DonationRequestStatus.PENDING);
        when(donationRequestRepository.findByIdAndNgoOrganisationIdWithDetails(pendingId, ngoOrgId)).thenReturn(Optional.of(pending));
        when(donationRequestRepository.save(any(DonationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        DonationRequestResponse cancelled = donationRequestService.cancelRequest(pendingId);
        assertEquals(DonationRequestStatus.CANCELLED, cancelled.getStatus());

        for (DonationRequestStatus nonPending : List.of(
                DonationRequestStatus.APPROVED, DonationRequestStatus.REJECTED, DonationRequestStatus.CANCELLED
        )) {
            UUID id = UUID.randomUUID();
            DonationRequest req = createRequestEntity(id, donation, verifiedNgoOrg, new BigDecimal("5.00"), nonPending);
            when(donationRequestRepository.findByIdAndNgoOrganisationIdWithDetails(id, ngoOrgId)).thenReturn(Optional.of(req));
            assertThrows(InvalidDonationRequestException.class, () -> donationRequestService.cancelRequest(id));
        }
    }

    // --- Provider & Quantity Reservation Tests ---

    @Test
    @DisplayName("Provider should view incoming requests for own donation and receive 404 for another provider's donation")
    void providerShouldViewRequestsForOwnDonationOnly() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID ownDonationId = UUID.randomUUID();
        FoodDonation ownDonation = createDonation(
                ownDonationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );
        DonationRequest req = createRequestEntity(
                UUID.randomUUID(), ownDonation, verifiedNgoOrg, new BigDecimal("8.00"), DonationRequestStatus.PENDING
        );
        req.setMessage("Bringing insulated boxes at 5 PM");
        req.setProviderResponse("Awaiting kitchen sign-off");

        when(foodDonationRepository.findById(ownDonationId)).thenReturn(Optional.of(ownDonation));
        when(donationRequestRepository.findByFoodDonationIdAndStatus(eq(ownDonationId), eq(DonationRequestStatus.PENDING), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(req)));

        PagedResponse<DonationRequestSummaryResponse> result =
                donationRequestService.getRequestsForDonation(ownDonationId, DonationRequestStatus.PENDING, 0, 10);
        assertEquals(1, result.getContent().size());
        assertEquals("Bringing insulated boxes at 5 PM", result.getContent().get(0).getMessage());
        assertEquals("Awaiting kitchen sign-off", result.getContent().get(0).getProviderResponse());

        // Another provider's donation -> 404
        Organisation otherProvider = createOrg(
                UUID.randomUUID(), "Other Kitchen", OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED
        );
        UUID otherDonationId = UUID.randomUUID();
        FoodDonation otherDonation = createDonation(
                otherDonationId, otherProvider, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );
        when(foodDonationRepository.findById(otherDonationId)).thenReturn(Optional.of(otherDonation));

        assertThrows(FoodDonationNotFoundException.class,
                () -> donationRequestService.getRequestsForDonation(otherDonationId, null, 0, 10));
    }

    @Test
    @DisplayName("Provider approval reserves quantity, leaves AVAILABLE if partial, and transitions to FULLY_RESERVED when total matched")
    void approvalShouldReserveQuantityAndTransitionWhenFull() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );

        UUID req1Id = UUID.randomUUID();
        DonationRequest req1 = createRequestEntity(req1Id, donation, verifiedNgoOrg, new BigDecimal("12.00"), DonationRequestStatus.PENDING);

        when(donationRequestRepository.findFoodDonationIdById(req1Id)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(req1Id)).thenReturn(Optional.of(req1));
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId)).thenReturn(BigDecimal.ZERO);
        when(donationRequestRepository.saveAndFlush(any(DonationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        DonationRequestResponse res1 = donationRequestService.approveRequest(req1Id);
        assertEquals(DonationRequestStatus.APPROVED, res1.getStatus());
        assertEquals(DonationStatus.AVAILABLE, donation.getStatus());
        verify(foodDonationRepository, never()).save(donation);
        verify(donationRequestRepository, never()).findByIdWithDetails(any());

        InOrder lockOrder = inOrder(donationRequestRepository, foodDonationRepository);
        lockOrder.verify(donationRequestRepository).findFoodDonationIdById(req1Id);
        lockOrder.verify(foodDonationRepository).findByIdForUpdate(donationId);
        lockOrder.verify(donationRequestRepository).findByIdForUpdate(req1Id);

        // Second approval uses remaining 8.00 -> FULLY_RESERVED
        Organisation ngo2 = createOrg(UUID.randomUUID(), "NGO 2", OrganisationType.NGO, OrganisationVerificationStatus.VERIFIED);
        UUID req2Id = UUID.randomUUID();
        DonationRequest req2 = createRequestEntity(req2Id, donation, ngo2, new BigDecimal("8.00"), DonationRequestStatus.PENDING);

        when(donationRequestRepository.findFoodDonationIdById(req2Id)).thenReturn(Optional.of(donationId));
        when(donationRequestRepository.findByIdForUpdate(req2Id)).thenReturn(Optional.of(req2));
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId)).thenReturn(new BigDecimal("12.00"));
        when(foodDonationRepository.save(donation)).thenReturn(donation);

        DonationRequestResponse res2 = donationRequestService.approveRequest(req2Id);
        assertEquals(DonationRequestStatus.APPROVED, res2.getStatus());
        assertEquals(DonationStatus.FULLY_RESERVED, donation.getStatus());
        verify(foodDonationRepository).save(donation);
        verify(donationRequestRepository, never()).findByIdWithDetails(any());
    }

    @Test
    @DisplayName("Approval should return 409 InsufficientDonationQuantityException when remaining quantity is insufficient")
    void approvalShouldFailWithConflictWhenInsufficientQuantity() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );
        UUID reqId = UUID.randomUUID();
        DonationRequest req = createRequestEntity(reqId, donation, verifiedNgoOrg, new BigDecimal("10.00"), DonationRequestStatus.PENDING);

        when(donationRequestRepository.findFoodDonationIdById(reqId)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(reqId)).thenReturn(Optional.of(req));
        // 15.00 already approved, only 5.00 remaining
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId)).thenReturn(new BigDecimal("15.00"));

        assertThrows(InsufficientDonationQuantityException.class, () -> donationRequestService.approveRequest(reqId));
        assertEquals(DonationRequestStatus.PENDING, req.getStatus());
        verify(donationRequestRepository, never()).saveAndFlush(any());
        verify(donationRequestRepository, never()).findByIdWithDetails(any());
    }

    @Test
    @DisplayName("Provider should reject PENDING request with response and not reserve quantity")
    void providerShouldRejectPendingRequest() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );
        UUID reqId = UUID.randomUUID();
        DonationRequest req = createRequestEntity(reqId, donation, verifiedNgoOrg, new BigDecimal("10.00"), DonationRequestStatus.PENDING);

        when(donationRequestRepository.findByIdWithDetails(reqId)).thenReturn(Optional.of(req));
        when(donationRequestRepository.save(any(DonationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        DonationRequestResponse response = donationRequestService.rejectRequest(
                reqId, new RejectDonationRequest("We cannot fulfil this request at the moment.")
        );

        assertEquals(DonationRequestStatus.REJECTED, response.getStatus());
        assertEquals("We cannot fulfil this request at the moment.", response.getProviderResponse());
        assertEquals(DonationStatus.AVAILABLE, donation.getStatus());
    }

    @Test
    @DisplayName("Provider cannot approve/reject already processed requests, unverified providers cannot approve/reject, and non-owners receive 404")
    void providerValidationAndOwnershipGuards() {
        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );

        // Unverified provider rejected
        UUID unverifiedProviderId = UUID.randomUUID();
        Organisation unverifiedProvider = createOrg(
                unverifiedProviderId, "Pending Kitchen", OrganisationType.PROVIDER, OrganisationVerificationStatus.PENDING
        );
        authenticateAs(unverifiedProviderId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.PENDING);
        when(organisationRepository.findById(unverifiedProviderId)).thenReturn(Optional.of(unverifiedProvider));
        assertThrows(AccessDeniedException.class, () -> donationRequestService.approveRequest(UUID.randomUUID()));
        assertThrows(AccessDeniedException.class, () -> donationRequestService.rejectRequest(UUID.randomUUID(), null));

        // Non-owner provider gets 404
        UUID otherProviderId = UUID.randomUUID();
        Organisation otherProvider = createOrg(
                otherProviderId, "Other Kitchen", OrganisationType.PROVIDER, OrganisationVerificationStatus.VERIFIED
        );
        authenticateAs(otherProviderId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(otherProviderId)).thenReturn(Optional.of(otherProvider));

        UUID reqId = UUID.randomUUID();
        DonationRequest req = createRequestEntity(reqId, donation, verifiedNgoOrg, new BigDecimal("5.00"), DonationRequestStatus.PENDING);
        when(donationRequestRepository.findFoodDonationIdById(reqId)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(reqId)).thenReturn(Optional.of(req));
        when(donationRequestRepository.findByIdWithDetails(reqId)).thenReturn(Optional.of(req));
        assertThrows(DonationRequestNotFoundException.class, () -> donationRequestService.approveRequest(reqId));
        assertThrows(DonationRequestNotFoundException.class, () -> donationRequestService.rejectRequest(reqId, null));

        // Owner cannot approve/reject already processed request
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));

        for (DonationRequestStatus terminal : List.of(
                DonationRequestStatus.APPROVED, DonationRequestStatus.REJECTED, DonationRequestStatus.CANCELLED
        )) {
            UUID processedId = UUID.randomUUID();
            DonationRequest processed = createRequestEntity(processedId, donation, verifiedNgoOrg, new BigDecimal("5.00"), terminal);
            when(donationRequestRepository.findFoodDonationIdById(processedId)).thenReturn(Optional.of(donationId));
            when(donationRequestRepository.findByIdForUpdate(processedId)).thenReturn(Optional.of(processed));
            when(donationRequestRepository.findByIdWithDetails(processedId)).thenReturn(Optional.of(processed));
            assertThrows(InvalidDonationRequestException.class, () -> donationRequestService.approveRequest(processedId));
            assertThrows(InvalidDonationRequestException.class, () -> donationRequestService.rejectRequest(processedId, null));
        }
    }

    @Test
    @DisplayName("PENDING, REJECTED, and CANCELLED requests must not reduce remaining quantity")
    void nonApprovedRequestsDoNotReduceRemainingQuantity() {
        authenticateAs(providerOrgId, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );
        UUID reqId = UUID.randomUUID();
        DonationRequest req = createRequestEntity(reqId, donation, verifiedNgoOrg, new BigDecimal("20.00"), DonationRequestStatus.PENDING);

        when(donationRequestRepository.findFoodDonationIdById(reqId)).thenReturn(Optional.of(donationId));
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.findByIdForUpdate(reqId)).thenReturn(Optional.of(req));
        // Only APPROVED requests are summed by repository; PENDING/REJECTED/CANCELLED contribute 0
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId)).thenReturn(BigDecimal.ZERO);
        when(donationRequestRepository.saveAndFlush(any(DonationRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(foodDonationRepository.save(donation)).thenReturn(donation);

        DonationRequestResponse res = donationRequestService.approveRequest(reqId);
        assertEquals(DonationRequestStatus.APPROVED, res.getStatus());
        assertEquals(DonationStatus.FULLY_RESERVED, donation.getStatus());
        verify(donationRequestRepository, never()).findByIdWithDetails(any());
    }

    @Test
    @DisplayName("Submit request validates against DB remaining quantity under FoodDonation lock")
    void submitRequestValidatesAgainstRemainingQuantity() {
        authenticateAs(ngoOrgId, UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE, OrganisationVerificationStatus.VERIFIED);
        when(organisationRepository.findById(ngoOrgId)).thenReturn(Optional.of(verifiedNgoOrg));
        when(organisationRepository.findById(providerOrgId)).thenReturn(Optional.of(verifiedProviderOrg));

        UUID donationId = UUID.randomUUID();
        FoodDonation donation = createDonation(
                donationId, verifiedProviderOrg, DonationStatus.AVAILABLE, new BigDecimal("20.00"), FIXED_NOW.plusHours(4)
        );
        when(foodDonationRepository.findByIdForUpdate(donationId)).thenReturn(Optional.of(donation));
        when(donationRequestRepository.existsByFoodDonationIdAndNgoOrganisationIdAndStatusIn(
                eq(donationId), eq(ngoOrgId), anyCollection()
        )).thenReturn(false);
        when(donationRequestRepository.sumApprovedQuantityByDonationId(donationId))
                .thenReturn(new BigDecimal("15.00"));

        InsufficientDonationQuantityException ex = assertThrows(
                InsufficientDonationQuantityException.class,
                () -> donationRequestService.submitDonationRequest(
                        donationId, new CreateDonationRequest(new BigDecimal("8.00"), "Need 8kg")
                )
        );
        assertTrue(ex.getMessage().contains("Remaining: 5.00"));
        verify(donationRequestRepository, never()).save(any());

        when(donationRequestRepository.save(any(DonationRequest.class))).thenAnswer(inv -> {
            DonationRequest saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        DonationRequestResponse ok = donationRequestService.submitDonationRequest(
                donationId, new CreateDonationRequest(new BigDecimal("5.00"), "Need 5kg")
        );
        assertEquals(DonationRequestStatus.PENDING, ok.getStatus());
        assertEquals(new BigDecimal("5.00"), ok.getRequestedQuantity());
    }
}
