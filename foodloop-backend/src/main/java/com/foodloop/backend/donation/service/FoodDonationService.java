package com.foodloop.backend.donation.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.donation.dto.BaseFoodDonationRequest;
import com.foodloop.backend.donation.dto.CreateFoodDonationRequest;
import com.foodloop.backend.donation.dto.FoodDonationResponse;
import com.foodloop.backend.donation.dto.UpdateFoodDonationRequest;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.exception.FoodDonationNotFoundException;
import com.foodloop.backend.donation.exception.InvalidDonationOperationException;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.organization.service.OrganisationVerificationService;
import com.foodloop.backend.user.entity.UserRole;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Service managing food donation creation, retrieval, updates, publication, and cancellation
 * for authenticated PROVIDER organisations.
 */
@Service
public class FoodDonationService {

    /**
     * Maximum allowed lead time in the future for {@code preparedAt} when creating or updating
     * a donation draft. A 7-day tolerance accommodates legitimate advance drafts (e.g., planned
     * catering or scheduled events) while rejecting unreasonably distant future timestamps.
     */
    public static final Duration MAX_ADVANCE_PREPARATION = Duration.ofDays(7);

    private final FoodDonationRepository foodDonationRepository;
    private final OrganisationRepository organisationRepository;
    private final OrganisationVerificationService organisationVerificationService;
    private final Clock clock;

    public FoodDonationService(
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService
    ) {
        this(foodDonationRepository, organisationRepository, organisationVerificationService, Clock.systemDefaultZone());
    }

    @Autowired
    public FoodDonationService(
            FoodDonationRepository foodDonationRepository,
            OrganisationRepository organisationRepository,
            OrganisationVerificationService organisationVerificationService,
            Clock clock
    ) {
        this.foodDonationRepository = foodDonationRepository;
        this.organisationRepository = organisationRepository;
        this.organisationVerificationService = organisationVerificationService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /**
     * Creates a new food donation in DRAFT status for the authenticated PROVIDER organisation.
     *
     * @param request validated donation creation payload
     * @return created donation response DTO
     */
    @Transactional
    public FoodDonationResponse createDonation(CreateFoodDonationRequest request) {
        if (request == null) {
            throw new InvalidDonationOperationException("Donation creation request cannot be null");
        }

        Organisation organisation = resolveAuthenticatedProviderOrganisation();
        validateDonationTiming(request.getPreparedAt(), request.getAvailableUntil());

        FoodDonation donation = new FoodDonation(
                request.getTitle(),
                request.getDescription(),
                request.getFoodCategory(),
                request.getQuantity(),
                request.getQuantityUnit(),
                request.getPreparedAt(),
                request.getAvailableUntil(),
                request.getStorageInstructions(),
                request.getAllergenInformation(),
                request.getFoodSafetyConfirmed(),
                request.getPickupAddress(),
                DonationStatus.DRAFT,
                organisation
        );

        FoodDonation saved = foodDonationRepository.save(donation);
        return FoodDonationResponse.fromEntity(saved);
    }

    /**
     * Retrieves a food donation belonging to the authenticated PROVIDER organisation.
     *
     * @param donationId ID of the donation
     * @return donation response DTO
     */
    @Transactional(readOnly = true)
    public FoodDonationResponse getDonationById(UUID donationId) {
        Organisation organisation = resolveAuthenticatedProviderOrganisation();
        FoodDonation donation = getOwnedDonation(donationId, organisation);
        return FoodDonationResponse.fromEntity(donation);
    }

    /**
     * Retrieves all food donations belonging to the authenticated PROVIDER organisation.
     *
     * @return list of donation response DTOs
     */
    @Transactional(readOnly = true)
    public List<FoodDonationResponse> getMyDonations() {
        Organisation organisation = resolveAuthenticatedProviderOrganisation();
        return foodDonationRepository.findByProviderOrganisationId(organisation.getId())
                .stream()
                .map(FoodDonationResponse::fromEntity)
                .toList();
    }

    /**
     * Updates an existing DRAFT food donation belonging to the authenticated PROVIDER organisation.
     *
     * @param donationId ID of the donation to update
     * @param request    validated update payload
     * @return updated donation response DTO
     */
    @Transactional
    public FoodDonationResponse updateDonation(UUID donationId, UpdateFoodDonationRequest request) {
        if (request == null) {
            throw new InvalidDonationOperationException("Donation update request cannot be null");
        }

        Organisation organisation = resolveAuthenticatedProviderOrganisation();
        FoodDonation donation = getOwnedDonation(donationId, organisation);

        if (donation.getStatus() != DonationStatus.DRAFT) {
            throw new InvalidDonationOperationException(
                    "Only DRAFT donations can be edited. Current status: " + donation.getStatus()
            );
        }

        validateDonationTiming(request.getPreparedAt(), request.getAvailableUntil());
        applyEditableFields(donation, request);

        FoodDonation saved = foodDonationRepository.save(donation);
        return FoodDonationResponse.fromEntity(saved);
    }

    /**
     * Publishes an eligible DRAFT donation (transitions DRAFT to AVAILABLE) after verifying
     * the provider organisation's live verification status, food safety confirmation, and expiration.
     *
     * @param donationId ID of the donation to publish
     * @return published donation response DTO
     */
    @Transactional
    public FoodDonationResponse publishDonation(UUID donationId) {
        Organisation organisation = resolveAuthenticatedProviderOrganisation();
        FoodDonation donation = getOwnedDonation(donationId, organisation);

        organisationVerificationService.validateOrganisationCanParticipate(organisation.getId());

        if (donation.getStatus() != DonationStatus.DRAFT) {
            throw new InvalidDonationOperationException(
                    "Only DRAFT donations can be published. Current status: " + donation.getStatus()
            );
        }

        if (!Boolean.TRUE.equals(donation.getFoodSafetyConfirmed())) {
            throw new InvalidDonationOperationException(
                    "Cannot publish donation without confirmed food safety"
            );
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (donation.getAvailableUntil() == null || !donation.getAvailableUntil().isAfter(now)) {
            throw new InvalidDonationOperationException("Cannot publish an expired donation");
        }

        try {
            donation.transitionStatus(DonationStatus.AVAILABLE);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new InvalidDonationOperationException(ex.getMessage(), ex);
        }

        FoodDonation saved = foodDonationRepository.save(donation);
        return FoodDonationResponse.fromEntity(saved);
    }

    /**
     * Cancels a food donation belonging to the authenticated PROVIDER organisation if permitted
     * by the donation's status transition rules and collection deadline.
     *
     * @param donationId ID of the donation to cancel
     * @return cancelled donation response DTO
     */
    @Transactional
    public FoodDonationResponse cancelDonation(UUID donationId) {
        Organisation organisation = resolveAuthenticatedProviderOrganisation();
        FoodDonation donation = getOwnedDonation(donationId, organisation);

        LocalDateTime now = LocalDateTime.now(clock);
        if ((donation.getStatus() == DonationStatus.AVAILABLE || donation.getStatus() == DonationStatus.FULLY_RESERVED)
                && (donation.getAvailableUntil() == null || !donation.getAvailableUntil().isAfter(now))) {
            throw new InvalidDonationOperationException(
                    "Cannot cancel an expired donation whose collection deadline has passed"
            );
        }

        try {
            donation.transitionStatus(DonationStatus.CANCELLED);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new InvalidDonationOperationException(ex.getMessage(), ex);
        }

        FoodDonation saved = foodDonationRepository.save(donation);
        return FoodDonationResponse.fromEntity(saved);
    }

    private Organisation resolveAuthenticatedProviderOrganisation() {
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

        if (userDetails.getRole() == UserRole.PLATFORM_ADMIN) {
            throw new AccessDeniedException("PLATFORM_ADMIN accounts cannot perform provider donation operations");
        }

        UUID organisationId = userDetails.getOrganizationId();
        if (organisationId == null) {
            throw new AccessDeniedException("Authenticated user is not associated with an organisation");
        }

        Organisation organisation = organisationRepository.findById(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", organisationId));

        if (organisation.getType() != OrganisationType.PROVIDER) {
            throw new AccessDeniedException("Only PROVIDER organisations can manage food donations");
        }

        return organisation;
    }

    private FoodDonation getOwnedDonation(UUID donationId, Organisation organisation) {
        if (donationId == null) {
            throw new IllegalArgumentException("Donation ID cannot be null");
        }

        FoodDonation donation = foodDonationRepository.findById(donationId)
                .orElseThrow(() -> new FoodDonationNotFoundException(donationId));

        if (donation.getProviderOrganisation() == null
                || !donation.getProviderOrganisation().getId().equals(organisation.getId())) {
            throw new AccessDeniedException("You do not have permission to access this donation");
        }

        return donation;
    }

    private void validateDonationTiming(LocalDateTime preparedAt, LocalDateTime availableUntil) {
        if (preparedAt == null) {
            throw new InvalidDonationOperationException("Preparation time is required");
        }
        if (availableUntil == null) {
            throw new InvalidDonationOperationException("Collection deadline is required");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (preparedAt.isAfter(now.plus(MAX_ADVANCE_PREPARATION))) {
            throw new InvalidDonationOperationException(
                    "Preparation time cannot be more than " + MAX_ADVANCE_PREPARATION.toDays() + " days in the future"
            );
        }
        if (!availableUntil.isAfter(preparedAt)) {
            throw new InvalidDonationOperationException("Collection deadline must be after preparation time");
        }
        if (!availableUntil.isAfter(now)) {
            throw new InvalidDonationOperationException("Collection deadline must be in the future");
        }
    }

    private void applyEditableFields(FoodDonation donation, BaseFoodDonationRequest request) {
        donation.setTitle(request.getTitle());
        donation.setDescription(request.getDescription());
        donation.setFoodCategory(request.getFoodCategory());
        donation.setQuantity(request.getQuantity());
        donation.setQuantityUnit(request.getQuantityUnit());
        donation.setPreparedAt(request.getPreparedAt());
        donation.setAvailableUntil(request.getAvailableUntil());
        donation.setStorageInstructions(request.getStorageInstructions());
        donation.setAllergenInformation(request.getAllergenInformation());
        donation.setFoodSafetyConfirmed(request.getFoodSafetyConfirmed());
        donation.setPickupAddress(request.getPickupAddress());
    }
}
