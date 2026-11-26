package com.kestrelprep.kestrelprep_backend.util;

import java.util.Locale;

public final class EmailUtils {

    private EmailUtils() {}

    /**
     * Normalizes an email address by trimming whitespace and converting to lowercase.
     */
    public static String normalize(String email) {
        if (email == null) {
            return "";
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Masks an email address for safe logging (e.g., "j***@gmail.com").
     */
    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "***";
        }
        String[] parts = email.split("@", 2);
        String local = parts[0];
        String domain = parts[1];
        if (local.length() <= 1) {
            return "*@" + domain;
        }
        return local.charAt(0) + "***@" + domain;
    }
}
