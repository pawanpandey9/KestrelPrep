package com.kestrelprep.kestrelprep_backend.util;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

public final class PasswordPolicyValidator {

    private PasswordPolicyValidator() {}

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password", "password123", "password1234", "1234567890",
            "123456789", "qwertyuiop", "admin12345", "letmein123",
            "iloveyou123", "welcome123", "monkey1234", "dragon1234",
            "football123", "master1234", "sunshine123", "princess123",
            "kestrelprep", "kestrelprep123"
    );

    /**
     * Validates password against production security policy:
     * 1. Min 10 characters.
     * 2. Max 72 BYTES (BCrypt hard limit).
     * 3. Must not match email address.
     * 4. Must not be in common passwords blacklist.
     */
    public static void validatePassword(String password, String email) {
        if (password == null || password.length() < 10) {
            throw new IllegalArgumentException("Password must be at least 10 characters long.");
        }

        byte[] bytes = password.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 72) {
            throw new IllegalArgumentException("Password must not exceed 72 bytes.");
        }

        if (email != null && !email.isBlank()) {
            String normEmail = EmailUtils.normalize(email);
            if (password.trim().toLowerCase(Locale.ROOT).equals(normEmail)) {
                throw new IllegalArgumentException("Password cannot be identical to your email address.");
            }
        }

        if (COMMON_PASSWORDS.contains(password.trim().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Password is too common and easily guessed. Please choose a stronger password.");
        }
    }
}
