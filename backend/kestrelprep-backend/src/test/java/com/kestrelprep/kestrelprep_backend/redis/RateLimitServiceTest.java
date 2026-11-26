package com.kestrelprep.kestrelprep_backend.redis;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

@ExtendWith(MockitoExtension.class)
class RateLimitServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private RedisScript<Long> rateLimitScript;

    private RateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        rateLimitService = new RateLimitService(redisTemplate, rateLimitScript);
    }

    @Test
    @DisplayName("checkLoginRateLimit allows request when within IP and email thresholds")
    void testCheckLoginRateLimitAllowed() {
        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:login:ip:192.168.1.1")),
                eq("60")
        )).thenReturn(1L);

        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:login:email:user@gmail.com")),
                eq("60")
        )).thenReturn(1L);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                rateLimitService.checkLoginRateLimit("192.168.1.1", "user@gmail.com"));
    }

    @Test
    @DisplayName("checkLoginRateLimit blocks request when IP limit exceeded")
    void testCheckLoginRateLimitIpBlocked() {
        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:login:ip:192.168.1.1")),
                eq("60")
        )).thenReturn(11L); // Limit is 10

        org.junit.jupiter.api.Assertions.assertThrows(RateLimitExceededException.class, () ->
                rateLimitService.checkLoginRateLimit("192.168.1.1", "user@gmail.com"));
    }

    @Test
    @DisplayName("checkLoginRateLimit blocks request when email limit exceeded")
    void testCheckLoginRateLimitEmailBlocked() {
        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:login:ip:192.168.1.1")),
                eq("60")
        )).thenReturn(2L);

        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:login:email:user@gmail.com")),
                eq("60")
        )).thenReturn(6L); // Limit is 5

        org.junit.jupiter.api.Assertions.assertThrows(RateLimitExceededException.class, () ->
                rateLimitService.checkLoginRateLimit("192.168.1.1", "user@gmail.com"));
    }

    @Test
    @DisplayName("checkSignupRateLimit validates IP limit")
    void testCheckSignupRateLimit() {
        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:signup:ip:10.0.0.1")),
                eq("60")
        )).thenReturn(3L);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                rateLimitService.checkSignupRateLimit("10.0.0.1"));

        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:signup:ip:10.0.0.1")),
                eq("60")
        )).thenReturn(6L); // Limit is 5

        org.junit.jupiter.api.Assertions.assertThrows(RateLimitExceededException.class, () ->
                rateLimitService.checkSignupRateLimit("10.0.0.1"));
    }

    @Test
    @DisplayName("checkForgotPasswordRateLimit checks 15-minute window limits")
    void testCheckForgotPasswordRateLimit() {
        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:forgot:ip:127.0.0.1")),
                eq("900")
        )).thenReturn(1L);

        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:forgot:email:user@gmail.com")),
                eq("900")
        )).thenReturn(1L);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                rateLimitService.checkForgotPasswordRateLimit("127.0.0.1", "user@gmail.com"));

        when(redisTemplate.execute(
                eq(rateLimitScript),
                eq(List.of("kestrelprep:ratelimit:forgot:email:user@gmail.com")),
                eq("900")
        )).thenReturn(4L); // Limit is 3

        org.junit.jupiter.api.Assertions.assertThrows(RateLimitExceededException.class, () ->
                rateLimitService.checkForgotPasswordRateLimit("127.0.0.1", "user@gmail.com"));
    }
}
