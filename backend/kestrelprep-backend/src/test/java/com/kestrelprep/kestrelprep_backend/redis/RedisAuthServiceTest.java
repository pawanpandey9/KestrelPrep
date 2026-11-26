package com.kestrelprep.kestrelprep_backend.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RedisAuthServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private RedisScript<Long> rateLimitScript;

    @Mock
    private RedisScript<Long> verifyFailedAttemptScript;

    @Mock
    private RedisScript<Long> storeResetTokenScript;

    @Mock
    private RedisScript<String> consumeResetTokenScript;

    private RedisAuthService redisAuthService;

    private static final String TEST_EMAIL = "test@gmail.com";
    private static final String TEST_OTP = "123456";

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        redisAuthService = new RedisAuthService(
                redisTemplate,
                rateLimitScript,
                verifyFailedAttemptScript,
                storeResetTokenScript,
                consumeResetTokenScript
        );
        ReflectionTestUtils.setField(
                redisAuthService,
                "otpHmacSecret",
                "very-secure-hmac-secret-at-least-32-bytes-long"
        );
        redisAuthService.validateAndInitHmac();
    }

    @Test
    @DisplayName("storeOtp hashes OTP with HMAC-SHA256, sets 5 min TTL, sets 60s cooldown, and increments hourly counter")
    void testStoreOtp() {
        redisAuthService.storeOtp(TEST_EMAIL, TEST_OTP);

        String expectedHmac = redisAuthService.hashOtpWithHmac(TEST_EMAIL, TEST_OTP);

        // Verify OTP hash stored with 300s TTL
        verify(valueOperations).set(
                eq("kestrelprep:auth:otp:signup:" + TEST_EMAIL),
                eq(expectedHmac),
                eq(300L),
                eq(TimeUnit.SECONDS)
        );

        // Verify cooldown key set with 60s TTL
        verify(valueOperations).set(
                eq("kestrelprep:auth:otp:cooldown:" + TEST_EMAIL),
                eq("1"),
                eq(60L),
                eq(TimeUnit.SECONDS)
        );

        // Verify hourly counter incremented via atomic script
        verify(redisTemplate).execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:auth:otp:hourly:" + TEST_EMAIL)),
                eq("3600")
        );

        // Verify previous failed attempts cleared
        verify(redisTemplate).delete("kestrelprep:auth:otp:attempts:" + TEST_EMAIL);
    }

    @Test
    @DisplayName("verifyOtp succeeds when correct OTP is supplied and cleans up Redis keys")
    void testVerifyOtpSuccess() {
        String hashedOtp = redisAuthService.hashOtpWithHmac(TEST_EMAIL, TEST_OTP);

        when(redisTemplate.hasKey("kestrelprep:auth:otp:lockout:" + TEST_EMAIL)).thenReturn(false);
        when(valueOperations.get("kestrelprep:auth:otp:signup:" + TEST_EMAIL)).thenReturn(hashedOtp);

        OtpVerificationResult result = redisAuthService.verifyOtp(TEST_EMAIL, TEST_OTP);

        assertTrue(result.isSuccess());
        assertEquals(OtpVerificationResult.Status.SUCCESS, result.getStatus());

        // Verify deletion of OTP and attempts counter
        verify(redisTemplate).delete("kestrelprep:auth:otp:signup:" + TEST_EMAIL);
        verify(redisTemplate).delete("kestrelprep:auth:otp:attempts:" + TEST_EMAIL);
    }

    @Test
    @DisplayName("verifyOtp returns expired status when OTP does not exist in Redis")
    void testVerifyOtpExpired() {
        when(redisTemplate.hasKey("kestrelprep:auth:otp:lockout:" + TEST_EMAIL)).thenReturn(false);
        when(valueOperations.get("kestrelprep:auth:otp:signup:" + TEST_EMAIL)).thenReturn(null);

        OtpVerificationResult result = redisAuthService.verifyOtp(TEST_EMAIL, TEST_OTP);

        assertFalse(result.isSuccess());
        assertEquals(OtpVerificationResult.Status.EXPIRED_OR_NOT_FOUND, result.getStatus());
    }

    @Test
    @DisplayName("verifyOtp increments failure counter via Lua on incorrect OTP and reports remaining attempts")
    void testVerifyOtpWrongCode() {
        String correctHashed = redisAuthService.hashOtpWithHmac(TEST_EMAIL, "654321");

        when(redisTemplate.hasKey("kestrelprep:auth:otp:lockout:" + TEST_EMAIL)).thenReturn(false);
        when(valueOperations.get("kestrelprep:auth:otp:signup:" + TEST_EMAIL)).thenReturn(correctHashed);
        when(redisTemplate.execute(eq(verifyFailedAttemptScript), anyList(), anyString())).thenReturn(2L);

        OtpVerificationResult result = redisAuthService.verifyOtp(TEST_EMAIL, "000000");

        assertFalse(result.isSuccess());
        assertEquals(OtpVerificationResult.Status.INVALID_OTP, result.getStatus());
        assertEquals(3, result.getRemainingAttempts()); // 5 - 2 = 3
    }

    @Test
    @DisplayName("verifyOtp triggers lockout after 5 consecutive failed attempts")
    void testVerifyOtpExhaustAttemptsTriggersLockout() {
        String correctHashed = redisAuthService.hashOtpWithHmac(TEST_EMAIL, "654321");

        when(redisTemplate.hasKey("kestrelprep:auth:otp:lockout:" + TEST_EMAIL)).thenReturn(false);
        when(valueOperations.get("kestrelprep:auth:otp:signup:" + TEST_EMAIL)).thenReturn(correctHashed);
        when(redisTemplate.execute(eq(verifyFailedAttemptScript), anyList(), anyString())).thenReturn(5L);

        OtpVerificationResult result = redisAuthService.verifyOtp(TEST_EMAIL, "000000");

        assertFalse(result.isSuccess());
        assertEquals(OtpVerificationResult.Status.LOCKED_OUT, result.getStatus());
    }

    @Test
    @DisplayName("verifyOtp immediately rejects locked-out user without checking OTP")
    void testVerifyOtpLockedOut() {
        when(redisTemplate.hasKey("kestrelprep:auth:otp:lockout:" + TEST_EMAIL)).thenReturn(true);
        when(redisTemplate.getExpire("kestrelprep:auth:otp:lockout:" + TEST_EMAIL, TimeUnit.SECONDS)).thenReturn(840L);

        OtpVerificationResult result = redisAuthService.verifyOtp(TEST_EMAIL, TEST_OTP);

        assertFalse(result.isSuccess());
        assertEquals(OtpVerificationResult.Status.LOCKED_OUT, result.getStatus());
        verify(valueOperations, never()).get("kestrelprep:auth:otp:signup:" + TEST_EMAIL);
    }

    @Test
    @DisplayName("isResendCooldownActive correctly checks cooldown key existence")
    void testResendCooldown() {
        when(redisTemplate.hasKey("kestrelprep:auth:otp:cooldown:" + TEST_EMAIL)).thenReturn(true);
        assertTrue(redisAuthService.isResendCooldownActive(TEST_EMAIL));

        when(redisTemplate.hasKey("kestrelprep:auth:otp:cooldown:" + TEST_EMAIL)).thenReturn(false);
        assertFalse(redisAuthService.isResendCooldownActive(TEST_EMAIL));
    }

    @Test
    @DisplayName("isHourlyCapReached detects when 5 resends have occurred in the hour")
    void testHourlyCapReached() {
        when(valueOperations.get("kestrelprep:auth:otp:hourly:" + TEST_EMAIL)).thenReturn("5");
        assertTrue(redisAuthService.isHourlyCapReached(TEST_EMAIL));

        when(valueOperations.get("kestrelprep:auth:otp:hourly:" + TEST_EMAIL)).thenReturn("4");
        assertFalse(redisAuthService.isHourlyCapReached(TEST_EMAIL));
    }

    @Test
    @DisplayName("storePasswordResetToken saves hashed token and executes atomic revocation script")
    void testStorePasswordResetToken() {
        String rawToken = "my-secret-reset-token";
        String expectedHash = redisAuthService.hashStringSha256(rawToken);

        redisAuthService.storePasswordResetToken(rawToken, TEST_EMAIL);

        verify(redisTemplate).execute(
                eq(storeResetTokenScript),
                eq(List.of("kestrelprep:auth:reset:user:" + TEST_EMAIL, "kestrelprep:auth:reset:" + expectedHash)),
                eq(expectedHash),
                eq("900"),
                eq(TEST_EMAIL)
        );
    }

    @Test
    @DisplayName("consumePasswordResetToken performs atomic single-use retrieval via Lua script")
    void testConsumePasswordResetToken() {
        String rawToken = "my-secret-reset-token";
        String expectedHash = redisAuthService.hashStringSha256(rawToken);

        when(redisTemplate.execute(
                eq(consumeResetTokenScript),
                eq(List.of("kestrelprep:auth:reset:" + expectedHash))
        )).thenReturn(TEST_EMAIL);

        String email = redisAuthService.consumePasswordResetToken(rawToken);

        assertEquals(TEST_EMAIL, email);

        // Subsequent call returns null (consumed)
        when(redisTemplate.execute(
                eq(consumeResetTokenScript),
                eq(List.of("kestrelprep:auth:reset:" + expectedHash))
        )).thenReturn(null);

        String secondAttempt = redisAuthService.consumePasswordResetToken(rawToken);
        assertNull(secondAttempt);
    }
}
