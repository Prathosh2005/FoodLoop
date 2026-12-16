package com.foodloop.backend.auth.service;

import com.foodloop.backend.auth.dto.AuthResponse;
import com.foodloop.backend.auth.dto.CurrentUserResponse;
import com.foodloop.backend.auth.dto.LoginRequest;
import com.foodloop.backend.auth.dto.RegisterRequest;
import com.foodloop.backend.auth.dto.UserRegistrationResponse;
import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.auth.validation.AuthInputNormalizer;
import com.foodloop.backend.common.exception.DuplicateResourceException;
import com.foodloop.backend.common.exception.ResourceNotFoundException;
import com.foodloop.backend.organization.dto.OrganisationResponse;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.user.dto.UserResponse;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Service orchestrating user and organisation authentication and registration business flows.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganisationRepository organisationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            OrganisationRepository organisationRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.organisationRepository = organisationRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * Registers a new organisation and its first administrator user in a single transaction.
     *
     * @param request Registration details
     * @return UserRegistrationResponse containing safe user and organisation views
     */
    @Transactional
    public UserRegistrationResponse register(RegisterRequest request) {
        // Enforce organisation type: must be PROVIDER or NGO
        if (request.getOrganisationType() != OrganisationType.PROVIDER &&
                request.getOrganisationType() != OrganisationType.NGO) {
            throw new IllegalArgumentException("Organisation type must be either PROVIDER or NGO");
        }

        if (AuthInputNormalizer.exceedsBcryptByteLimit(request.getPassword())) {
            throw new IllegalArgumentException(
                    "Password cannot exceed " + AuthInputNormalizer.MAX_BCRYPT_PASSWORD_BYTES + " UTF-8 bytes"
            );
        }

        String normalizedEmail = AuthInputNormalizer.normalizeEmail(request.getEmail());
        String normalizedOrgEmail = AuthInputNormalizer.normalizeEmail(request.getOrganisationEmail());
        String normalizedRegistrationNumber =
                AuthInputNormalizer.normalizeRegistrationNumber(request.getRegistrationNumber());

        // Validate uniqueness of user email without leaking sensitive identifiers
        if (userRepository.existsByEmail(normalizedEmail)
                || userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email address already exists");
        }

        // Validate uniqueness of organisation registration number
        if (organisationRepository.existsByRegistrationNumber(normalizedRegistrationNumber)
                || organisationRepository.existsByRegistrationNumberIgnoreCase(normalizedRegistrationNumber)) {
            throw new DuplicateResourceException("An organisation with this registration number already exists");
        }

        // Validate uniqueness of organisation email
        if (organisationRepository.existsByEmail(normalizedOrgEmail)
                || organisationRepository.existsByEmailIgnoreCase(normalizedOrgEmail)) {
            throw new DuplicateResourceException("An organisation with this email address already exists");
        }

        // Create organisation with PENDING verification status
        Organisation organisation = new Organisation(
                request.getOrganisationName(),
                request.getOrganisationType(),
                request.getDescription(),
                normalizedOrgEmail,
                request.getOrganisationPhone(),
                normalizedRegistrationNumber,
                request.getAddress(),
                OrganisationVerificationStatus.PENDING
        );
        Organisation savedOrganisation = organisationRepository.save(organisation);

        // First user must always receive ORGANIZATION_ADMIN role and ACTIVE status
        User user = new User(
                request.getFirstName(),
                request.getLastName(),
                normalizedEmail,
                passwordEncoder.encode(request.getPassword()),
                request.getPhoneNumber(),
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.ACTIVE,
                savedOrganisation
        );
        User savedUser = userRepository.save(user);

        return new UserRegistrationResponse(
                UserResponse.fromEntity(savedUser),
                OrganisationResponse.fromEntity(savedOrganisation),
                "Registration successful. Organisation verification is currently pending review."
        );
    }

    /**
     * Authenticates a user with email and password and returns a JWT response.
     *
     * @param request Login credentials
     * @return AuthResponse with JWT token and user/organisation metadata
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = AuthInputNormalizer.normalizeEmail(request.getEmail());
        User user = (normalizedEmail == null
                ? Optional.<User>empty()
                : userRepository.findByEmail(normalizedEmail)
                        .or(() -> userRepository.findFirstByEmailIgnoreCase(normalizedEmail)))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (AuthInputNormalizer.exceedsBcryptByteLimit(request.getPassword())
                || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        if (user.getStatus() == UserStatus.LOCKED) {
            throw new LockedException("User account is locked. Please contact support.");
        }

        if (user.getStatus() == UserStatus.INACTIVE) {
            throw new DisabledException("User account is inactive. Please contact your organization administrator.");
        }

        CustomUserDetails userDetails = CustomUserDetails.fromUser(user);
        String token = jwtService.generateToken(userDetails);

        OrganisationResponse orgResponse = user.getOrganization() != null
                ? OrganisationResponse.fromEntity(user.getOrganization())
                : null;

        return new AuthResponse(
                token,
                "Bearer",
                jwtService.getExpirationMs(),
                UserResponse.fromEntity(user),
                orgResponse
        );
    }

    /**
     * Retrieves the authenticated user's fresh database profile and organisation details
     * from {@link SecurityContextHolder} without issuing a new JWT.
     *
     * @return CurrentUserResponse containing current user and optional organisation state
     */
    @Transactional(readOnly = true)
    public CurrentUserResponse getCurrentUserSession() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized: Authentication required");
        }

        if (!userDetails.isAccountNonLocked()) {
            throw new LockedException("User account is locked. Please contact support.");
        }

        if (!userDetails.isEnabled()) {
            throw new DisabledException("User account is inactive. Please contact your organization administrator.");
        }

        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userDetails.getId()));

        if (user.getStatus() == UserStatus.LOCKED) {
            throw new LockedException("User account is locked. Please contact support.");
        }

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("User account is inactive. Please contact your organization administrator.");
        }

        OrganisationResponse orgResponse = null;
        String reviewReason = null;
        if (user.getOrganization() != null) {
            UUID orgId = user.getOrganization().getId();
            Organisation organisation = organisationRepository.findById(orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Organisation", "id", orgId));
            orgResponse = OrganisationResponse.fromEntity(organisation);
            reviewReason = organisation.getReviewReason();
        }

        return new CurrentUserResponse(UserResponse.fromEntity(user), orgResponse, reviewReason);
    }
}
