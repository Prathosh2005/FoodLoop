package com.foodloop.backend.auth.validation;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Shared normalization and BCrypt boundary helpers for authentication and registration inputs.
 */
public final class AuthInputNormalizer {

    public static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    private AuthInputNormalizer() {
    }

    /**
     * Trims leading/trailing whitespace and converts email addresses to lowercase using {@link Locale#ROOT}.
     */
    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Trims leading/trailing whitespace and converts organisation registration numbers to uppercase
     * using {@link Locale#ROOT}.
     */
    public static String normalizeRegistrationNumber(String registrationNumber) {
        return registrationNumber == null ? null : registrationNumber.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Returns {@code true} when the UTF-8 byte encoding of {@code password} exceeds BCrypt's 72-byte limit.
     */
    public static boolean exceedsBcryptByteLimit(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES;
    }
}
