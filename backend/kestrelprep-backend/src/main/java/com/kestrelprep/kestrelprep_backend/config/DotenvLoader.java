package com.kestrelprep.kestrelprep_backend.config;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads .env configuration files into System properties so Spring Boot and JavaMailSender
 * receive all environment variables seamlessly in local development.
 */
public final class DotenvLoader {

    private static final Logger log = LoggerFactory.getLogger(DotenvLoader.class);
    private static volatile boolean loaded = false;

    private DotenvLoader() {}

    public static synchronized Map<String, Object> load() {
        Map<String, Object> loadedProperties = new LinkedHashMap<>();

        List<Path> candidateFiles = findCandidateEnvFiles();
        for (Path envFile : candidateFiles) {
            Map<String, String> parsed = parseEnvFile(envFile);
            if (!parsed.isEmpty()) {
                for (Map.Entry<String, String> entry : parsed.entrySet()) {
                    String key = entry.getKey();
                    String value = entry.getValue();

                    // Put into result map
                    loadedProperties.put(key, value);

                    // Set into System properties if not already set by OS environment or JVM args
                    if (System.getProperty(key) == null && System.getenv(key) == null) {
                        System.setProperty(key, value);
                    }

                    // Provide sensible cross-mappings for mail settings
                    if ("SMTP_USER".equals(key)) {
                        if (System.getProperty("MAIL_USERNAME") == null && System.getenv("MAIL_USERNAME") == null) {
                            System.setProperty("MAIL_USERNAME", value);
                        }
                    } else if ("SMTP_PASS".equals(key)) {
                        if (System.getProperty("MAIL_PASSWORD") == null && System.getenv("MAIL_PASSWORD") == null) {
                            System.setProperty("MAIL_PASSWORD", value);
                        }
                    }
                }

                if (!loaded) {
                    log.info("Loaded {} environment variables from {}", parsed.size(), envFile.toAbsolutePath().normalize());
                }
            }
        }

        loaded = true;
        return Collections.unmodifiableMap(loadedProperties);
    }

    private static List<Path> findCandidateEnvFiles() {
        List<Path> files = new ArrayList<>();

        Path cwd = Paths.get("").toAbsolutePath();

        // 1. Root and standard directories relative to CWD
        List<Path> searchDirs = new ArrayList<>();
        searchDirs.add(cwd);
        searchDirs.add(cwd.resolve("backend").resolve("kestrelprep-backend"));

        // Walk up parents (up to 4 levels) to find project root or backend folder
        Path parent = cwd.getParent();
        for (int i = 0; i < 4 && parent != null; i++) {
            searchDirs.add(parent);
            searchDirs.add(parent.resolve("backend").resolve("kestrelprep-backend"));
            parent = parent.getParent();
        }

        for (Path dir : searchDirs) {
            Path candidate = dir.resolve(".env");
            if (Files.isRegularFile(candidate) && !files.contains(candidate.toAbsolutePath().normalize())) {
                files.add(candidate.toAbsolutePath().normalize());
            }
        }

        return files;
    }

    private static Map<String, String> parseEnvFile(Path path) {
        Map<String, String> props = new LinkedHashMap<>();
        if (!Files.isRegularFile(path)) {
            return props;
        }

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }

                if (line.startsWith("export ")) {
                    line = line.substring(7).trim();
                }

                int eqIdx = line.indexOf('=');
                if (eqIdx <= 0) {
                    continue;
                }

                String key = line.substring(0, eqIdx).trim();
                String rawValue = line.substring(eqIdx + 1).trim();

                // Strip surrounding single or double quotes
                if ((rawValue.startsWith("\"") && rawValue.endsWith("\"") && rawValue.length() >= 2) ||
                    (rawValue.startsWith("'") && rawValue.endsWith("'") && rawValue.length() >= 2)) {
                    rawValue = rawValue.substring(1, rawValue.length() - 1);
                }

                if (!key.isEmpty()) {
                    props.put(key, rawValue);
                }
            }
        } catch (IOException e) {
            log.warn("Could not read .env file at {}: {}", path, e.getMessage());
        }

        return props;
    }
}
