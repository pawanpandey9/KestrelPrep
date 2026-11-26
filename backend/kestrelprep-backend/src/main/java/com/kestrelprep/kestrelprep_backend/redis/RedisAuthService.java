package com.kestrelprep.kestrelprep_backend.redis;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

import jakarta.annotation.PostConstruct;

@Service
public class RedisAuthService {

    private static final Logger log = LoggerFactory.getLogger(RedisAuthService.class);

    private static final String PREFIX = "kestrelprep:auth:";
    private static final String OTP_KEY_PREFIX = PREFIX + "otp:signup:";
    private static final String OTP_ATTEMPTS_PREFIX = PREFIX + "otp:attempts:";
    private static final String OTP_LOCKOUT_PREFIX = PREFIX + "otp:lockout:";
    private static final String OTP_COOLDOWN_PREFIX = PREFIX + "otp:cooldown:";
    private static final String OTP_HOURLY_PREFIX = PREFIX + "otp:hourly:";
    private static final String RESET_TOKEN_PREFIX = PREFIX + "reset:";
    private static final String RESET_USER_PREFIX = PREFIX + "reset:user:";

    private static final long OTP_TTL_SECONDS = 300L;         // 5 minutes
    private static final long LOCKOUT_TTL_SECONDS = 900L;     // 15 minutes
    private static final long COOLDOWN_TTL_SECONDS = 60L;     // 60 seconds
    private static final long HOURLY_TTL_SECONDS = 3600L;     // 1 hour
    private static final long RESET_TOKEN_TTL_SECONDS = 900L; // 15 minutes
    private static final int MAX_RESENDS_PER_HOUR = 5;

    private record ExpiringEntry(String value, long expiresAtMillis) {
        boolean isExpired() {
            return System.currentTimeMillis() > expiresAtMillis;
        }
    }

    // In-memory fallback stores when Redis is unavailable (e.g. local dev without Redis container)
    private final Map<String, ExpiringEntry> fallbackOtpStore = new ConcurrentHashMap<>();
    private final Map<String, Long> fallbackCooldownStore = new ConcurrentHashMap<>();
    private final Map<String, Integer> fallbackHourlyStore = new ConcurrentHashMap<>();
    private final Map<String, ExpiringEntry> fallbackResetTokenStore = new ConcurrentHashMap<>();
    private final Map<String, Integer> fallbackAttemptsStore = new ConcurrentHashMap<>();
    private final Map<String, Long> fallbackLockoutStore = new ConcurrentHashMap<>();

    private final StringRedisTemplate redisTemplate;
    private final RedisScript<Long> rateLimitScript;
    private final RedisScript<Long> verifyFailedAttemptScript;
    private final RedisScript<Long> storeResetTokenScript;
    private final RedisScript<String> consumeResetTokenScript;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${otp.hmac.secret:}")
    private String otpHmacSecret;

    private byte[] hmacKeyBytes;

    public RedisAuthService(
            StringRedisTemplate redisTemplate,
            RedisScript<Long> rateLimitScript,
            RedisScript<Long> verifyFailedAttemptScript,
            RedisScript<Long> storeResetTokenScript,
            RedisScript<String> consumeResetTokenScript
    ) {
        this.redisTemplate = redisTemplate;
        this.rateLimitScript = rateLimitScript;
        this.verifyFailedAttemptScript = verifyFailedAttemptScript;
        this.storeResetTokenScript = storeResetTokenScript;
        this.consumeResetTokenScript = consumeResetTokenScript;
    }

    @PostConstruct
    public void validateAndInitHmac() {
        if (otpHmacSecret == null || otpHmacSecret.trim().isEmpty()) {
            throw new IllegalStateException(
                    "OTP_HMAC_SECRET environment variable is missing. It must be provided and be at least 32 bytes (256 bits)."
            );
        }
        byte[] bytes = otpHmacSecret.trim().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException(
                    "OTP_HMAC_SECRET must be at least 32 bytes long. Current length: " + bytes.length
            );
        }
        this.hmacKeyBytes = bytes;
    }

    /**
     * Generates a cryptographically secure, zero-padded 6-digit OTP (e.g. "004217").
     */
    public String generateSecureOtp() {
        return String.format("%06d", secureRandom.nextInt(1_000_000));
    }

    /**
     * Store OTP with HMAC-SHA256 (keyed by secret, input email:otp), 5-min TTL,
     * atomic 60s cooldown (SET NX EX), and atomic hourly counter.
     * Uses Redis if reachable, falls back to in-memory store if Redis is unavailable.
     */
    public void storeOtp(String rawEmail, String plainOtp) {
        String email = EmailUtils.normalize(rawEmail);
        String hashedOtp = hashOtpWithHmac(email, plainOtp);

        try {
            // Store hashed OTP with 5 min TTL
            redisTemplate.opsForValue().set(
                    OTP_KEY_PREFIX + email,
                    hashedOtp,
                    OTP_TTL_SECONDS,
                    TimeUnit.SECONDS
            );

            // Set 60-second cooldown atomically (SET NX EX)
            redisTemplate.opsForValue().set(
                    OTP_COOLDOWN_PREFIX + email,
                    "1",
                    COOLDOWN_TTL_SECONDS,
                    TimeUnit.SECONDS
            );

            // Atomic increment hourly send counter with 1 hour TTL
            redisTemplate.execute(
                    rateLimitScript,
                    List.of(OTP_HOURLY_PREFIX + email),
                    String.valueOf(HOURLY_TTL_SECONDS)
            );

            // Reset failed attempts for the user on new OTP issuance
            redisTemplate.delete(OTP_ATTEMPTS_PREFIX + email);

            log.info("OTP HMAC hash stored successfully in Redis for user.");
            return;
        } catch (Exception e) {
            log.warn("Redis failure storing OTP ({}). Using in-memory fallback.", e.getMessage());
        }

        // In-memory fallback
        long now = System.currentTimeMillis();
        fallbackOtpStore.put(email, new ExpiringEntry(hashedOtp, now + (OTP_TTL_SECONDS * 1000)));
        fallbackCooldownStore.put(email, now + (COOLDOWN_TTL_SECONDS * 1000));
        fallbackAttemptsStore.remove(email);
        fallbackHourlyStore.merge(email, 1, Integer::sum);
        log.info("OTP stored in memory fallback cache (5 min TTL).");
    }

    /**
     * Atomically check and activate cooldown (SET NX EX).
     * Returns true if cooldown was acquired (allowed to send), false if cooldown is active.
     */
    public boolean tryAcquireResendCooldown(String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                    OTP_COOLDOWN_PREFIX + email,
                    "1",
                    Duration.ofSeconds(COOLDOWN_TTL_SECONDS)
            );
            return Boolean.TRUE.equals(acquired);
        } catch (Exception e) {
            long now = System.currentTimeMillis();
            Long cdUntil = fallbackCooldownStore.get(email);
            if (cdUntil == null || now >= cdUntil) {
                fallbackCooldownStore.put(email, now + (COOLDOWN_TTL_SECONDS * 1000));
                return true;
            }
            return false;
        }
    }

    public boolean isResendCooldownActive(String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(OTP_COOLDOWN_PREFIX + email));
        } catch (Exception e) {
            Long cdUntil = fallbackCooldownStore.get(email);
            return cdUntil != null && System.currentTimeMillis() < cdUntil;
        }
    }

    public long getResendCooldownRemainingSeconds(String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        try {
            Long ttl = redisTemplate.getExpire(OTP_COOLDOWN_PREFIX + email, TimeUnit.SECONDS);
            return (ttl != null && ttl > 0) ? ttl : 0L;
        } catch (Exception e) {
            Long cdUntil = fallbackCooldownStore.get(email);
            if (cdUntil != null && cdUntil > System.currentTimeMillis()) {
                return (cdUntil - System.currentTimeMillis()) / 1000;
            }
            return 0L;
        }
    }

    /**
     * Check if hourly resend cap (5 emails per hour) has been reached.
     */
    public boolean isHourlyCapReached(String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        try {
            String countStr = redisTemplate.opsForValue().get(OTP_HOURLY_PREFIX + email);
            if (countStr != null) {
                try {
                    return Integer.parseInt(countStr) >= MAX_RESENDS_PER_HOUR;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
            return false;
        } catch (Exception e) {
            Integer count = fallbackHourlyStore.get(email);
            return count != null && count >= MAX_RESENDS_PER_HOUR;
        }
    }

    public boolean isLockedOut(String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(OTP_LOCKOUT_PREFIX + email));
        } catch (Exception e) {
            Long lockedUntil = fallbackLockoutStore.get(email);
            return lockedUntil != null && System.currentTimeMillis() < lockedUntil;
        }
    }

    public long getLockoutRemainingSeconds(String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        try {
            Long ttl = redisTemplate.getExpire(OTP_LOCKOUT_PREFIX + email, TimeUnit.SECONDS);
            return (ttl != null && ttl > 0) ? ttl : 0L;
        } catch (Exception e) {
            Long lockedUntil = fallbackLockoutStore.get(email);
            if (lockedUntil != null && lockedUntil > System.currentTimeMillis()) {
                return (lockedUntil - System.currentTimeMillis()) / 1000;
            }
            return 0L;
        }
    }

    /**
     * Verifies OTP using HMAC-SHA256 and constant-time comparison.
     * Enforces max 5 failed attempts lockout.
     * Uses Redis if available, in-memory fallback if Redis is down.
     */
    public OtpVerificationResult verifyOtp(String rawEmail, String plainOtp) {
        String email = EmailUtils.normalize(rawEmail);
        String inputHmac = hashOtpWithHmac(email, plainOtp);

        try {
            // 1. Check if locked out
            if (isLockedOut(email)) {
                long remaining = getLockoutRemainingSeconds(email);
                return OtpVerificationResult.lockedOut(remaining);
            }

            // 2. Fetch stored hashed OTP from Redis
            String storedHmac = redisTemplate.opsForValue().get(OTP_KEY_PREFIX + email);
            if (storedHmac != null) {
                boolean matches = MessageDigest.isEqual(
                        storedHmac.getBytes(StandardCharsets.UTF_8),
                        inputHmac.getBytes(StandardCharsets.UTF_8)
                );

                if (matches) {
                    redisTemplate.delete(OTP_KEY_PREFIX + email);
                    redisTemplate.delete(OTP_ATTEMPTS_PREFIX + email);
                    fallbackOtpStore.remove(email);
                    log.info("OTP verification succeeded via Redis.");
                    return OtpVerificationResult.success();
                }

                Long attempts = redisTemplate.execute(
                        verifyFailedAttemptScript,
                        List.of(
                                OTP_ATTEMPTS_PREFIX + email,
                                OTP_LOCKOUT_PREFIX + email,
                                OTP_KEY_PREFIX + email
                        ),
                        String.valueOf(LOCKOUT_TTL_SECONDS)
                );

                int attemptsCount = attempts != null ? attempts.intValue() : 1;
                if (attemptsCount >= 5) {
                    log.warn("Exceeded max OTP verification attempts in Redis. Lockout activated for 15 minutes.");
                    return OtpVerificationResult.lockedOut(LOCKOUT_TTL_SECONDS);
                }

                int remainingAttempts = 5 - attemptsCount;
                log.warn("OTP verification failed in Redis. Remaining attempts: {}", remainingAttempts);
                return OtpVerificationResult.invalid(remainingAttempts);
            }
        } catch (Exception e) {
            log.warn("Redis failure during OTP verification ({}). Checking in-memory fallback.", e.getMessage());
        }

        // 3. In-memory fallback verification
        if (isLockedOut(email)) {
            return OtpVerificationResult.lockedOut(LOCKOUT_TTL_SECONDS);
        }

        ExpiringEntry entry = fallbackOtpStore.get(email);
        if (entry == null || entry.isExpired()) {
            fallbackOtpStore.remove(email);
            return OtpVerificationResult.expired();
        }

        boolean matches = MessageDigest.isEqual(
                entry.value().getBytes(StandardCharsets.UTF_8),
                inputHmac.getBytes(StandardCharsets.UTF_8)
        );

        if (matches) {
            fallbackOtpStore.remove(email);
            fallbackAttemptsStore.remove(email);
            log.info("OTP verification succeeded via in-memory fallback for user.");
            return OtpVerificationResult.success();
        }

        int attempts = fallbackAttemptsStore.merge(email, 1, Integer::sum);
        if (attempts >= 5) {
            fallbackLockoutStore.put(email, System.currentTimeMillis() + (LOCKOUT_TTL_SECONDS * 1000));
            fallbackOtpStore.remove(email);
            log.warn("Exceeded max OTP verification attempts in memory. Lockout activated for 15 minutes.");
            return OtpVerificationResult.lockedOut(LOCKOUT_TTL_SECONDS);
        }

        int remainingAttempts = 5 - attempts;
        log.warn("OTP verification failed in memory. Remaining attempts: {}", remainingAttempts);
        return OtpVerificationResult.invalid(remainingAttempts);
    }

    /**
     * Store password reset token hash with 15-minute TTL.
     */
    public void storePasswordResetToken(String rawToken, String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        String hashedToken = hashStringSha256(rawToken);

        try {
            redisTemplate.execute(
                    storeResetTokenScript,
                    List.of(RESET_USER_PREFIX + email, RESET_TOKEN_PREFIX + hashedToken),
                    hashedToken,
                    String.valueOf(RESET_TOKEN_TTL_SECONDS),
                    email
            );
            log.info("Password reset token hash stored in Redis.");
            return;
        } catch (Exception e) {
            log.warn("Redis failure storing password reset token ({}). Using in-memory fallback.", e.getMessage());
        }

        fallbackResetTokenStore.entrySet().removeIf(e -> email.equalsIgnoreCase(e.getValue().value()));
        fallbackResetTokenStore.put(hashedToken, new ExpiringEntry(email, System.currentTimeMillis() + (RESET_TOKEN_TTL_SECONDS * 1000)));
        log.info("Password reset token stored in memory fallback.");
    }

    /**
     * Atomically get and delete password reset token (single-use).
     */
    public String consumePasswordResetToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return null;
        }

        String hashedToken = hashStringSha256(rawToken);
        try {
            String email = redisTemplate.execute(
                    consumeResetTokenScript,
                    List.of(RESET_TOKEN_PREFIX + hashedToken)
            );

            if (email != null) {
                log.info("Password reset token consumed successfully from Redis.");
                fallbackResetTokenStore.remove(hashedToken);
                return EmailUtils.normalize(email);
            }
        } catch (Exception e) {
            log.warn("Redis failure consuming reset token ({}). Checking in-memory fallback.", e.getMessage());
        }

        ExpiringEntry entry = fallbackResetTokenStore.remove(hashedToken);
        if (entry != null && !entry.isExpired()) {
            log.info("Password reset token consumed successfully from memory.");
            return EmailUtils.normalize(entry.value());
        }

        log.warn("Password reset token was not found or already consumed.");
        return null;
    }

    /**
     * Invalidates cached token version for a user.
     */
    public void evictUserTokenVersion(String userId) {
        if (userId != null && !userId.isBlank()) {
            try {
                redisTemplate.delete("kestrelprep:cache:user:tokenver:" + userId);
            } catch (Exception e) {
                log.debug("Failed to evict token version cache for user: {}", e.getMessage());
            }
        }
    }

    /**
     * HMAC-SHA256 calculation for 6-digit OTP using server-side secret and email.
     */
    public String hashOtpWithHmac(String email, String otp) {
        if (otp == null) {
            return "";
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKeyBytes, "HmacSHA256"));
            String payload = EmailUtils.normalize(email) + ":" + otp.trim();
            byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (Exception e) {
            throw new IllegalStateException("Error computing HMAC-SHA256 for OTP", e);
        }
    }

    /**
     * Plain SHA-256 for 256-bit cryptographically secure reset tokens.
     */
    public String hashStringSha256(String input) {
        if (input == null) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encoded = digest.digest(input.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(encoded);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
