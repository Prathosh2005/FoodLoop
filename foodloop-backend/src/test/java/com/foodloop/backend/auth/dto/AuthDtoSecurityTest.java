package com.foodloop.backend.auth.dto;

import com.foodloop.backend.organization.dto.OrganisationResponse;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.user.dto.UserResponse;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AuthDtoSecurityTest {

    @Test
    @DisplayName("Verify that AuthResponse and UserRegistrationResponse do not have any password or hash fields")
    void verifyNoPasswordHashInResponses() {
        // Assert AuthResponse fields
        for (Field field : AuthResponse.class.getDeclaredFields()) {
            assertNotEquals("password", field.getName().toLowerCase());
            assertNotEquals("passwordhash", field.getName().toLowerCase());
        }

        // Assert UserRegistrationResponse fields
        for (Field field : UserRegistrationResponse.class.getDeclaredFields()) {
            assertNotEquals("password", field.getName().toLowerCase());
            assertNotEquals("passwordhash", field.getName().toLowerCase());
        }
    }

    @Test
    @DisplayName("Verify AuthResponse correctly extracts organisation verification status")
    void verifyAuthResponseVerificationStatus() {
        UUID orgId = UUID.randomUUID();
        OrganisationResponse org = new OrganisationResponse(
                orgId, "Helping Hands", OrganisationType.NGO, "Rescue food",
                "ngo@help.org", "1234567890", "REG-123", "Main St",
                OrganisationVerificationStatus.VERIFIED, null, null
        );

        UserResponse user = new UserResponse(
                UUID.randomUUID(), "Alice", "Smith", "Alice Smith", "alice@help.org",
                "1234567890", UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE,
                orgId, "Helping Hands", null, null
        );

        AuthResponse authResponse = new AuthResponse("token123", "Bearer", 86400000L, user, org);

        assertEquals("token123", authResponse.getToken());
        assertEquals("Bearer", authResponse.getTokenType());
        assertEquals(86400000L, authResponse.getExpiresIn());
        assertEquals(OrganisationVerificationStatus.VERIFIED, authResponse.getOrganisationVerificationStatus());
    }

    @Test
    @DisplayName("RegisterRequest enforces 72 UTF-8 byte password limit including multibyte characters and normalizes emails")
    void registerRequestValidatesUtf8ByteLimitAndNormalizesEmails() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            RegisterRequest exact72 = new RegisterRequest(
                    "Alice", "Smith", "  Alice@Help.ORG  ", "\u20AC".repeat(24), "123",
                    "Helping Hands", OrganisationType.NGO, "  Org@Help.ORG  ", "123", " reg-1 ", "Main St", "Desc"
            );
            assertEquals("alice@help.org", exact72.getEmail());
            assertEquals("org@help.org", exact72.getOrganisationEmail());
            assertEquals("REG-1", exact72.getRegistrationNumber());
            assertTrue(validator.validate(exact72).isEmpty(), "24 x 3-byte chars (72 bytes) must be accepted");

            RegisterRequest exact72Ascii = new RegisterRequest(
                    "Alice", "Smith", "alice@help.org", "p".repeat(72), "123",
                    "Helping Hands", OrganisationType.NGO, "org@help.org", "123", "REG-1", "Main St", "Desc"
            );
            assertTrue(validator.validate(exact72Ascii).isEmpty(), "72 ASCII bytes must be accepted");

            RegisterRequest over75Multibyte = new RegisterRequest(
                    "Alice", "Smith", "alice@help.org", "\u20AC".repeat(25), "123",
                    "Helping Hands", OrganisationType.NGO, "org@help.org", "123", "REG-1", "Main St", "Desc"
            );
            Set<ConstraintViolation<RegisterRequest>> multibyteViolations = validator.validate(over75Multibyte);
            assertFalse(multibyteViolations.isEmpty());
            assertTrue(multibyteViolations.stream()
                    .anyMatch(v -> "password".equals(v.getPropertyPath().toString())
                            && v.getMessage().contains("72 UTF-8 bytes")));

            RegisterRequest over73Ascii = new RegisterRequest(
                    "Alice", "Smith", "alice@help.org", "p".repeat(73), "123",
                    "Helping Hands", OrganisationType.NGO, "org@help.org", "123", "REG-1", "Main St", "Desc"
            );
            Set<ConstraintViolation<RegisterRequest>> asciiViolations = validator.validate(over73Ascii);
            assertFalse(asciiViolations.isEmpty());
            assertTrue(asciiViolations.stream()
                    .anyMatch(v -> "password".equals(v.getPropertyPath().toString())));
        }
    }
}
