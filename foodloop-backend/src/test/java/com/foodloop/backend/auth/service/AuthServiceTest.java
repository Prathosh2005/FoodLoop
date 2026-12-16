package com.foodloop.backend.auth.service;

import com.foodloop.backend.auth.dto.AuthResponse;
import com.foodloop.backend.auth.dto.CurrentUserResponse;
import com.foodloop.backend.auth.dto.LoginRequest;
import com.foodloop.backend.auth.dto.RegisterRequest;
import com.foodloop.backend.auth.dto.UserRegistrationResponse;
import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.common.exception.DuplicateResourceException;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrganisationRepository organisationRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, organisationRepository, passwordEncoder, jwtService);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private RegisterRequest createSampleRegisterRequest(OrganisationType orgType) {
        return new RegisterRequest(
                "Jane",
                "Doe",
                "jane@restaurant.com",
                "SecurePassword123!",
                "123-456-7890",
                "Green Table Restaurant",
                orgType,
                "info@greentable.com",
                "123-456-7890",
                "REG-987654",
                "100 Broadway, NY",
                "Eco-friendly dining"
        );
    }

    @Test
    @DisplayName("Should successfully register a new organisation and first user")
    void shouldRegisterSuccessfully() {
        RegisterRequest request = createSampleRegisterRequest(OrganisationType.PROVIDER);

        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(organisationRepository.existsByRegistrationNumber(request.getRegistrationNumber())).thenReturn(false);
        when(organisationRepository.existsByEmail(request.getOrganisationEmail())).thenReturn(false);
        when(passwordEncoder.encode("SecurePassword123!")).thenReturn("$2a$10$hashedPassword");

        when(organisationRepository.save(any(Organisation.class))).thenAnswer(invocation -> {
            Organisation org = invocation.getArgument(0);
            ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
            return org;
        });

        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
            return user;
        });

        UserRegistrationResponse response = authService.register(request);

        assertNotNull(response);
        assertNotNull(response.getUser());
        assertNotNull(response.getOrganisation());
        assertEquals("Jane", response.getUser().getFirstName());
        assertEquals("Doe", response.getUser().getLastName());
        assertEquals("jane@restaurant.com", response.getUser().getEmail());
        assertEquals(UserRole.ORGANIZATION_ADMIN, response.getUser().getRole());
        assertEquals(UserStatus.ACTIVE, response.getUser().getStatus());

        assertEquals("Green Table Restaurant", response.getOrganisation().getName());
        assertEquals(OrganisationType.PROVIDER, response.getOrganisation().getType());
        assertEquals(OrganisationVerificationStatus.PENDING, response.getOrganisation().getVerificationStatus());

        verify(organisationRepository).save(argThat(org ->
                org.getVerificationStatus() == OrganisationVerificationStatus.PENDING &&
                        org.getName().equals("Green Table Restaurant")
        ));

        verify(userRepository).save(argThat(u ->
                u.getRole() == UserRole.ORGANIZATION_ADMIN &&
                        u.getStatus() == UserStatus.ACTIVE &&
                        u.getPasswordHash().equals("$2a$10$hashedPassword")
        ));
    }

    @Test
    @DisplayName("Should reject registration when user email is already registered")
    void shouldRejectDuplicateUserEmail() {
        RegisterRequest request = createSampleRegisterRequest(OrganisationType.NGO);
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> authService.register(request));
        verify(organisationRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject registration when organisation registration number already exists")
    void shouldRejectDuplicateRegistrationNumber() {
        RegisterRequest request = createSampleRegisterRequest(OrganisationType.PROVIDER);
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(organisationRepository.existsByRegistrationNumber(request.getRegistrationNumber())).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> authService.register(request));
        verify(organisationRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject registration when organisation email already exists")
    void shouldRejectDuplicateOrganisationEmail() {
        RegisterRequest request = createSampleRegisterRequest(OrganisationType.PROVIDER);
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(organisationRepository.existsByRegistrationNumber(request.getRegistrationNumber())).thenReturn(false);
        when(organisationRepository.existsByEmail(request.getOrganisationEmail())).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> authService.register(request));
        verify(organisationRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should login successfully with valid credentials and return JWT AuthResponse")
    void shouldLoginSuccessfully() {
        LoginRequest request = new LoginRequest("user@example.com", "PlainPassword123");

        Organisation org = new Organisation(
                "Food Help",
                OrganisationType.NGO,
                "Rescue food",
                "contact@foodhelp.org",
                "1112223333",
                "REG-NGO-1",
                "City Center",
                OrganisationVerificationStatus.VERIFIED
        );
        ReflectionTestUtils.setField(org, "id", UUID.randomUUID());

        User user = new User(
                "Sam",
                "Smith",
                "user@example.com",
                "$2a$10$hashedPassword",
                "1112223333",
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.ACTIVE,
                org
        );
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("PlainPassword123", "$2a$10$hashedPassword")).thenReturn(true);
        when(jwtService.generateToken(any())).thenReturn("mocked.jwt.token");
        when(jwtService.getExpirationMs()).thenReturn(86400000L);

        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("mocked.jwt.token", response.getToken());
        assertEquals("Bearer", response.getTokenType());
        assertEquals(86400000L, response.getExpiresIn());
        assertEquals("user@example.com", response.getUser().getEmail());
        assertEquals(OrganisationVerificationStatus.VERIFIED, response.getOrganisationVerificationStatus());
    }

    @Test
    @DisplayName("Should reject login when email is not found")
    void shouldRejectLoginWhenUserNotFound() {
        LoginRequest request = new LoginRequest("unknown@example.com", "somePassword");
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("Should reject login when password does not match")
    void shouldRejectLoginWhenPasswordWrong() {
        LoginRequest request = new LoginRequest("user@example.com", "WrongPassword");
        User user = new User(
                "Sam",
                "Smith",
                "user@example.com",
                "$2a$10$hashedPassword",
                null,
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.ACTIVE,
                null
        );

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("WrongPassword", "$2a$10$hashedPassword")).thenReturn(false);

        assertThrows(BadCredentialsException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("Should reject login when user account is LOCKED")
    void shouldRejectLoginWhenAccountLocked() {
        LoginRequest request = new LoginRequest("user@example.com", "CorrectPassword");
        User user = new User(
                "Sam",
                "Smith",
                "user@example.com",
                "$2a$10$hashedPassword",
                null,
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.LOCKED,
                null
        );

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("CorrectPassword", "$2a$10$hashedPassword")).thenReturn(true);

        assertThrows(LockedException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("Should reject login when user account is INACTIVE")
    void shouldRejectLoginWhenAccountInactive() {
        LoginRequest request = new LoginRequest("user@example.com", "CorrectPassword");
        User user = new User(
                "Sam",
                "Smith",
                "user@example.com",
                "$2a$10$hashedPassword",
                null,
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.INACTIVE,
                null
        );

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("CorrectPassword", "$2a$10$hashedPassword")).thenReturn(true);

        assertThrows(DisabledException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("getCurrentUserSession should return fresh provider user and organisation even when JWT claim was PENDING")
    void shouldReturnFreshCurrentSessionForProviderWithStaleClaim() {
        Organisation org = new Organisation(
                "Fresh Deli", OrganisationType.PROVIDER, "Bakery", "deli@example.com",
                "1234567890", "REG-PROV-1", "10 Market St", OrganisationVerificationStatus.VERIFIED
        );
        UUID orgId = UUID.randomUUID();
        ReflectionTestUtils.setField(org, "id", orgId);

        User user = new User(
                "Alex", "Cook", "alex@deli.com", "$2a$10$hash",
                "1234567890", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, org
        );
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);

        CustomUserDetails stalePrincipal = new CustomUserDetails(
                userId, "alex@deli.com", "hash", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                orgId, "Fresh Deli", OrganisationVerificationStatus.PENDING,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(stalePrincipal, null, stalePrincipal.getAuthorities())
        );

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(organisationRepository.findById(orgId)).thenReturn(Optional.of(org));

        CurrentUserResponse session = authService.getCurrentUserSession();

        assertNotNull(session);
        assertEquals(userId, session.getUser().getId());
        assertEquals(UserRole.ORGANIZATION_ADMIN, session.getUser().getRole());
        assertNotNull(session.getOrganisation());
        assertEquals(OrganisationType.PROVIDER, session.getOrganisation().getType());
        assertEquals(OrganisationVerificationStatus.VERIFIED, session.getOrganisationVerificationStatus());
    }

    @Test
    @DisplayName("getCurrentUserSession should return NGO session even when organisation is PENDING")
    void shouldAllowPendingNgoToRetrieveCurrentSession() {
        Organisation org = new Organisation(
                "Hope Pantry", OrganisationType.NGO, "Food bank", "hope@ngo.org",
                "9998887777", "REG-NGO-9", "50 Oak Ave", OrganisationVerificationStatus.PENDING
        );
        UUID orgId = UUID.randomUUID();
        ReflectionTestUtils.setField(org, "id", orgId);

        User user = new User(
                "Maya", "Rao", "maya@ngo.org", "$2a$10$hash",
                null, UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE, org
        );
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);

        CustomUserDetails principal = CustomUserDetails.fromUser(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(organisationRepository.findById(orgId)).thenReturn(Optional.of(org));

        CurrentUserResponse session = authService.getCurrentUserSession();

        assertEquals(UserRole.ORGANIZATION_MEMBER, session.getUser().getRole());
        assertEquals(OrganisationType.NGO, session.getOrganisation().getType());
        assertEquals(OrganisationVerificationStatus.PENDING, session.getOrganisationVerificationStatus());
    }

    @Test
    @DisplayName("getCurrentUserSession should return PLATFORM_ADMIN without organisation fields")
    void shouldReturnPlatformAdminWithoutOrganisationFields() {
        User admin = new User(
                "Root", "Admin", "admin@foodloop.org", "$2a$10$hash",
                null, UserRole.PLATFORM_ADMIN, UserStatus.ACTIVE, null
        );
        UUID adminId = UUID.randomUUID();
        ReflectionTestUtils.setField(admin, "id", adminId);

        CustomUserDetails principal = CustomUserDetails.fromUser(admin);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );

        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));

        CurrentUserResponse session = authService.getCurrentUserSession();

        assertEquals(UserRole.PLATFORM_ADMIN, session.getUser().getRole());
        assertNull(session.getOrganisation());
        assertNull(session.getOrganisationVerificationStatus());
        verify(organisationRepository, never()).findById(any());
    }

    @Test
    @DisplayName("getCurrentUserSession should reject unauthenticated, LOCKED, or INACTIVE users")
    void shouldRejectUnauthenticatedLockedOrInactiveUsersOnGetCurrentSession() {
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> authService.getCurrentUserSession());

        User locked = new User(
                "Locked", "User", "locked@foodloop.org", "$2a$10$hash",
                null, UserRole.ORGANIZATION_ADMIN, UserStatus.LOCKED, null
        );
        UUID lockedId = UUID.randomUUID();
        ReflectionTestUtils.setField(locked, "id", lockedId);
        CustomUserDetails activePrincipal = new CustomUserDetails(
                lockedId, "locked@foodloop.org", "hash", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                null, null, null, Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(activePrincipal, null, activePrincipal.getAuthorities())
        );
        when(userRepository.findById(lockedId)).thenReturn(Optional.of(locked));
        assertThrows(LockedException.class, () -> authService.getCurrentUserSession());

        User inactive = new User(
                "Inactive", "User", "inactive@foodloop.org", "$2a$10$hash",
                null, UserRole.ORGANIZATION_MEMBER, UserStatus.INACTIVE, null
        );
        ReflectionTestUtils.setField(inactive, "id", lockedId);
        when(userRepository.findById(lockedId)).thenReturn(Optional.of(inactive));
        assertThrows(DisabledException.class, () -> authService.getCurrentUserSession());
    }

    @Test
    @DisplayName("Should normalize user email, org email, and registration number on register and hide identifiers in conflict errors")
    void shouldNormalizeInputsOnRegisterAndAvoidConflictLeakage() {
        RegisterRequest rawRequest = new RegisterRequest(
                "Jane",
                "Doe",
                "  Jane.Doe@Restaurant.COM ",
                "a".repeat(72),
                "123-456-7890",
                "Green Table Restaurant",
                OrganisationType.PROVIDER,
                "  Info@GreenTable.ORG ",
                "123-456-7890",
                "  reg-987654  ",
                "100 Broadway, NY",
                "Eco-friendly dining"
        );

        assertEquals("jane.doe@restaurant.com", rawRequest.getEmail());
        assertEquals("info@greentable.org", rawRequest.getOrganisationEmail());
        assertEquals("REG-987654", rawRequest.getRegistrationNumber());

        when(userRepository.existsByEmail("jane.doe@restaurant.com")).thenReturn(false);
        when(organisationRepository.existsByRegistrationNumber("REG-987654")).thenReturn(false);
        when(organisationRepository.existsByEmail("info@greentable.org")).thenReturn(false);
        when(passwordEncoder.encode("a".repeat(72))).thenReturn("$2a$10$hash72");
        when(organisationRepository.save(any(Organisation.class))).thenAnswer(inv -> {
            Organisation org = inv.getArgument(0);
            ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
            return org;
        });
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User user = inv.getArgument(0);
            ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
            return user;
        });

        UserRegistrationResponse resp = authService.register(rawRequest);
        assertEquals("jane.doe@restaurant.com", resp.getUser().getEmail());
        assertEquals("info@greentable.org", resp.getOrganisation().getEmail());
        assertEquals("REG-987654", resp.getOrganisation().getRegistrationNumber());

        // Duplicate error message must not leak raw email or registration number
        when(userRepository.existsByEmail("jane.doe@restaurant.com")).thenReturn(true);
        DuplicateResourceException dupEmail = assertThrows(DuplicateResourceException.class,
                () -> authService.register(rawRequest));
        assertFalse(dupEmail.getMessage().contains("jane.doe@restaurant.com"));
    }

    @Test
    @DisplayName("Should reject passwords exceeding 72 UTF-8 bytes and allow multibyte passwords up to 72 UTF-8 bytes")
    void shouldEnforceUtf8BcryptByteLimitOnRegisterAndLogin() {
        // 24 x 3-byte Euro signs = 72 UTF-8 bytes (accepted); 25 = 75 bytes (rejected)
        String ok72Bytes = "\u20AC".repeat(24);
        String over75Bytes = "\u20AC".repeat(25);
        String over73Ascii = "a".repeat(73);

        RegisterRequest tooLongMultibyte = new RegisterRequest(
                "Jane", "Doe", "jane@test.com", over75Bytes, null,
                "Org Name", OrganisationType.NGO, "org@test.com", null, "REG-1", null, null
        );
        RegisterRequest tooLongAscii = new RegisterRequest(
                "Jane", "Doe", "jane@test.com", over73Ascii, null,
                "Org Name", OrganisationType.NGO, "org@test.com", null, "REG-1", null, null
        );

        assertThrows(IllegalArgumentException.class, () -> authService.register(tooLongMultibyte));
        assertThrows(IllegalArgumentException.class, () -> authService.register(tooLongAscii));
        verify(passwordEncoder, never()).encode(any());

        // Login with case-varied whitespace-padded email and legacy IgnoreCase fallback
        User legacyUser = new User(
                "Jane", "Doe", "Jane@Legacy.COM", "$2a$10$hash", null,
                UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, null
        );
        when(userRepository.findByEmail("jane@legacy.com")).thenReturn(Optional.empty());
        when(userRepository.findFirstByEmailIgnoreCase("jane@legacy.com")).thenReturn(Optional.of(legacyUser));
        when(passwordEncoder.matches(ok72Bytes, "$2a$10$hash")).thenReturn(true);
        when(jwtService.generateToken(any())).thenReturn("jwt-72");

        AuthResponse okLogin = authService.login(new LoginRequest("  JANE@LEGACY.COM  ", ok72Bytes));
        assertEquals("jwt-72", okLogin.getToken());

        // Over-72 byte login password must fail as BadCredentialsException without hitting BCrypt
        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("jane@legacy.com", over75Bytes)));
        verify(passwordEncoder, never()).matches(eq(over75Bytes), any());
    }
}
