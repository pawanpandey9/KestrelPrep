package com.kestrelprep.kestrelprep_backend.service;

import java.security.SecureRandom;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

@Service
public class IdeIntegrationService {

    private static final long PAIRING_TTL_MS = 15 * 60 * 1000L; // 15 minutes
    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();

    public static class SharedCodeSnippet {
        private String fileName;
        private String language;
        private String content;
        private long updatedAt;

        public SharedCodeSnippet() {}

        public SharedCodeSnippet(String fileName, String language, String content, long updatedAt) {
            this.fileName = fileName;
            this.language = language;
            this.content = content;
            this.updatedAt = updatedAt;
        }

        public String getFileName() { return fileName; }
        public void setFileName(String fileName) { this.fileName = fileName; }
        public String getLanguage() { return language; }
        public void setLanguage(String language) { this.language = language; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public long getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(long updatedAt) { this.updatedAt = updatedAt; }
    }

    public static class PairingSession {
        private final String sessionId;
        private final String pairingCode;
        private final String userEmail;
        private final long createdAt;
        private final long expiresAt;
        private volatile boolean connected;
        private volatile String deviceName;
        private volatile String ideToken;
        private volatile SharedCodeSnippet latestSnippet;

        public PairingSession(String sessionId, String pairingCode, String userEmail, long expiresAt) {
            this.sessionId = sessionId;
            this.pairingCode = pairingCode;
            this.userEmail = userEmail;
            this.createdAt = System.currentTimeMillis();
            this.expiresAt = expiresAt;
            this.connected = false;
        }

        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

        public String getSessionId() { return sessionId; }
        public String getPairingCode() { return pairingCode; }
        public String getUserEmail() { return userEmail; }
        public long getCreatedAt() { return createdAt; }
        public long getExpiresAt() { return expiresAt; }
        public boolean isConnected() { return connected; }
        public void setConnected(boolean connected) { this.connected = connected; }
        public String getDeviceName() { return deviceName; }
        public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
        public String getIdeToken() { return ideToken; }
        public void setIdeToken(String ideToken) { this.ideToken = ideToken; }
        public SharedCodeSnippet getLatestSnippet() { return latestSnippet; }
        public void setLatestSnippet(SharedCodeSnippet snippet) { this.latestSnippet = snippet; }
    }

    // Stores active sessions by sessionId and by pairingCode
    private final Map<String, PairingSession> sessionsById = new ConcurrentHashMap<>();
    private final Map<String, PairingSession> sessionsByCode = new ConcurrentHashMap<>();
    private final Map<String, PairingSession> sessionsByIdeToken = new ConcurrentHashMap<>();

    public PairingSession createPairingSession(String userEmail) {
        cleanExpiredSessions();

        String sessionId = UUID.randomUUID().toString();
        String pairingCode = generatePairingCode();
        long expiresAt = System.currentTimeMillis() + PAIRING_TTL_MS;

        PairingSession session = new PairingSession(sessionId, pairingCode, userEmail, expiresAt);
        sessionsById.put(sessionId, session);
        sessionsByCode.put(pairingCode.toUpperCase(), session);

        return session;
    }

    public PairingSession claimPairing(String pairingCode, String deviceName) {
        cleanExpiredSessions();

        if (pairingCode == null || pairingCode.isBlank()) {
            throw new IllegalArgumentException("Pairing code cannot be blank.");
        }

        String normalizedCode = pairingCode.trim().toUpperCase().replace("-", "");
        PairingSession session = sessionsByCode.get(normalizedCode);

        // Also check with hyphen if stored with hyphen
        if (session == null) {
            session = sessionsByCode.get(pairingCode.trim().toUpperCase());
        }

        if (session == null || session.isExpired()) {
            throw new IllegalArgumentException("Invalid or expired pairing code. Please generate a new code in the interview page.");
        }

        String ideToken = "ide_" + UUID.randomUUID().toString().replace("-", "");
        session.setConnected(true);
        session.setDeviceName(deviceName != null && !deviceName.isBlank() ? deviceName : "VS Code");
        session.setIdeToken(ideToken);

        sessionsByIdeToken.put(ideToken, session);

        return session;
    }

    public PairingSession getSession(String sessionId) {
        cleanExpiredSessions();
        PairingSession session = sessionsById.get(sessionId);
        if (session == null || session.isExpired()) {
            return null;
        }
        return session;
    }

    public boolean shareCode(String ideToken, String fileName, String language, String content) {
        cleanExpiredSessions();

        if (ideToken == null || ideToken.isBlank()) {
            throw new IllegalArgumentException("Missing IDE authorization token.");
        }

        PairingSession session = sessionsByIdeToken.get(ideToken.trim());
        if (session == null || session.isExpired()) {
            throw new IllegalArgumentException("Session expired or invalid IDE token.");
        }

        SharedCodeSnippet snippet = new SharedCodeSnippet(
                fileName != null ? fileName : "code.txt",
                language != null ? language : "plaintext",
                content != null ? content : "",
                System.currentTimeMillis()
        );

        session.setLatestSnippet(snippet);
        return true;
    }

    private String generatePairingCode() {
        StringBuilder sb = new StringBuilder("KP-");
        for (int i = 0; i < 4; i++) {
            sb.append(CHARS.charAt(random.nextInt(CHARS.length())));
        }
        return sb.toString();
    }

    private void cleanExpiredSessions() {
        long now = System.currentTimeMillis();
        sessionsById.entrySet().removeIf(entry -> entry.getValue().isExpired());
        sessionsByCode.entrySet().removeIf(entry -> entry.getValue().isExpired());
        sessionsByIdeToken.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }
}
