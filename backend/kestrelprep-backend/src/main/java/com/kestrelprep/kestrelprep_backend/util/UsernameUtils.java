package com.kestrelprep.kestrelprep_backend.util;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalizes, validates, and generates unique candidate usernames.
 */
public final class UsernameUtils {

    private static final Pattern VALID_USERNAME = Pattern.compile("^[a-z0-9_.-]{3,30}$");

    private UsernameUtils() {
    }

    /** Strips leading '@' and lowercases/trims a username handle. */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim();
        if (cleaned.startsWith("@")) {
            cleaned = cleaned.substring(1);
        }
        return cleaned.toLowerCase(Locale.ROOT);
    }

    /** Returns true when the normalized username satisfies handle constraints. */
    public static boolean isValid(String username) {
        return username != null && VALID_USERNAME.matcher(username).matches();
    }

    /**
     * Generates a valid base handle from a display name or email local-part,
     * falling back to "candidate" if no alphanumeric characters exist.
     */
    public static String deriveBaseUsername(String name, String email) {
        String source = (name != null && !name.isBlank()) ? name : "";
        if (source.isBlank() && email != null && email.contains("@")) {
            source = email.substring(0, email.indexOf('@'));
        }

        String sanitized = source.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_.-]+", "_")
                .replaceAll("^[._-]+|[._-]+$", "");

        if (sanitized.length() < 3) {
            sanitized = (sanitized + "candidate").substring(0, Math.min(9, sanitized.length() + 9));
        }
        if (sanitized.length() > 24) {
            sanitized = sanitized.substring(0, 24);
        }
        return sanitized;
    }

    /**
     * Generates a unique username not yet taken in UserRepository.
     */
    public static String generateUniqueUsername(String name, String email, UserRepository userRepository) {
        String base = deriveBaseUsername(name, email);
        String candidate = base;
        int suffix = 1;
        while (userRepository.findByUsernameIgnoreCase(candidate) != null) {
            String num = String.valueOf(suffix++);
            int maxBaseLen = Math.max(3, 30 - num.length());
            String prefix = base.length() > maxBaseLen ? base.substring(0, maxBaseLen) : base;
            candidate = prefix + num;
        }
        return candidate;
    }

    /**
     * Returns the user's persisted username, or a deterministic fallback derived from name/email.
     */
    public static String displayUsername(User user) {
        if (user == null) {
            return "";
        }
        if (user.getUsername() != null && !user.getUsername().isBlank()) {
            return user.getUsername();
        }
        return deriveBaseUsername(user.getName(), user.getEmail());
    }
}
