package com.kestrelprep.kestrelprep_backend.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import redis.embedded.RedisServer;

/**
 * Integration test running real Redis commands and atomic Lua scripts
 * against an embedded Redis server instance (no mocks).
 */
class RedisRealIntegrationTest {

    private static RedisServer redisServer;
    private static int redisPort;
    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;
    private static RedisAuthService redisAuthService;
    private static RateLimitService rateLimitService;

    @BeforeAll
    static void setUpAll() throws IOException {
        // Find an open port
        try (ServerSocket socket = new ServerSocket(0)) {
            redisPort = socket.getLocalPort();
        }

        redisServer = new RedisServer(redisPort);
        redisServer.start();

        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration("127.0.0.1", redisPort);
        connectionFactory = new LettuceConnectionFactory(config);
        connectionFactory.afterPropertiesSet();

        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();

        RedisConfig redisConfig = new RedisConfig();

        redisAuthService = new RedisAuthService(
                redisTemplate,
                redisConfig.rateLimitScript(),
                redisConfig.verifyFailedAttemptScript(),
                redisConfig.storeResetTokenScript(),
                redisConfig.consumeResetTokenScript()
        );

        ReflectionTestUtils.setField(
                redisAuthService,
                "otpHmacSecret",
                "this-is-a-very-secure-hmac-secret-for-otp-at-least-32-bytes"
        );
        redisAuthService.validateAndInitHmac();

        rateLimitService = new RateLimitService(redisTemplate, redisConfig.rateLimitScript());
    }

    @AfterAll
    static void tearDownAll() throws IOException {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
        if (redisServer != null) {
            redisServer.stop();
        }
    }

    @Test
    @DisplayName("Real Redis: SecureRandom 6-digit OTP is 6 digits zero-padded")
    void testSecureRandomOtpFormat() {
        for (int i = 0; i < 50; i++) {
            String otp = redisAuthService.generateSecureOtp();
            assertNotNull(otp);
            assertEquals(6, otp.length());
            assertTrue(otp.matches("\\d{6}"), "OTP must be 6 digits: " + otp);
        }
    }

    @Test
    @DisplayName("Real Redis: storeOtp and verifyOtp with HMAC-SHA256 and constant-time match")
    void testRealOtpSuccess() {
        String email = "alice@example.com";
        String otp = redisAuthService.generateSecureOtp();

        redisAuthService.storeOtp(email, otp);

        // Verification should succeed
        OtpVerificationResult result = redisAuthService.verifyOtp(email, otp);
        assertTrue(result.isSuccess());

        // OTP should now be deleted from Redis
        assertNull(redisTemplate.opsForValue().get("kestrelprep:auth:otp:signup:" + email));
    }

    @Test
    @DisplayName("Real Redis: Atomic token storage revokes prior outstanding token for same user")
    void testRealResetTokenRevocation() {
        String email = "bob@example.com";
        String token1 = "token-1-abc-123-random";
        String token2 = "token-2-xyz-789-random";

        // Issue token 1
        redisAuthService.storePasswordResetToken(token1, email);
        String hash1 = redisAuthService.hashStringSha256(token1);
        assertEquals(email, redisTemplate.opsForValue().get("kestrelprep:auth:reset:" + hash1));

        // Issue token 2 for the same user
        redisAuthService.storePasswordResetToken(token2, email);
        String hash2 = redisAuthService.hashStringSha256(token2);

        // Assert token 1 was atomically deleted
        assertNull(redisTemplate.opsForValue().get("kestrelprep:auth:reset:" + hash1), "Prior token must be revoked");

        // Assert token 2 is active
        assertEquals(email, redisTemplate.opsForValue().get("kestrelprep:auth:reset:" + hash2));

        // Consume token 2 (single-use)
        String consumedEmail = redisAuthService.consumePasswordResetToken(token2);
        assertEquals(email, consumedEmail);

        // Second consumption must fail (single-use)
        assertNull(redisAuthService.consumePasswordResetToken(token2));
    }

    @Test
    @DisplayName("Real Redis: 20 concurrent threads failing OTP verification triggers lockout and deletes OTP")
    void testRealConcurrentFailedAttemptsLockout() throws Exception {
        String email = "charlie@example.com";
        String correctOtp = "999888";

        redisAuthService.storeOtp(email, correctOtp);

        int threadCount = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Callable<OtpVerificationResult>> tasks = new ArrayList<>();

        // 20 threads submitting wrong OTP concurrently
        for (int i = 0; i < threadCount; i++) {
            tasks.add(() -> redisAuthService.verifyOtp(email, "000000"));
        }

        List<Future<OtpVerificationResult>> results = executor.invokeAll(tasks);
        executor.shutdown();

        int lockedOutCount = 0;
        for (Future<OtpVerificationResult> future : results) {
            OtpVerificationResult res = future.get();
            if (res.getStatus() == OtpVerificationResult.Status.LOCKED_OUT) {
                lockedOutCount++;
            }
        }

        // Lockout must have been activated
        assertTrue(redisAuthService.isLockedOut(email), "Account must be locked out");
        assertTrue(lockedOutCount > 0, "At least one call observed lockout");

        // OTP key must have been deleted by the Lua script upon reaching 5 attempts
        assertNull(
                redisTemplate.opsForValue().get("kestrelprep:auth:otp:signup:" + email),
                "OTP key must be deleted upon lockout"
        );
    }

    @Test
    @DisplayName("Real Redis: Atomic rate-limiting Lua script enforces IP and email thresholds")
    void testRealRateLimiter() {
        String ip = "192.168.1.100";
        String email = "dan@example.com";

        // Login limit is 10 for IP, 5 for email
        for (int i = 0; i < 5; i++) {
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                    rateLimitService.checkLoginRateLimit(ip, email));
        }

        // 6th request fails on email limit (5/min)
        org.junit.jupiter.api.Assertions.assertThrows(RateLimitExceededException.class, () ->
                rateLimitService.checkLoginRateLimit(ip, email));
    }
}
