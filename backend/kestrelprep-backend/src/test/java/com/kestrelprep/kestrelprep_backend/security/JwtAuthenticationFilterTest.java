package com.kestrelprep.kestrelprep_backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private FilterChain filterChain;

    private JwtService jwtService;
    private JwtAuthenticationFilter filter;

    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();

        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "jwtSecret", SECRET);
        jwtService.validateAndInitKey();

        filter = new JwtAuthenticationFilter(jwtService, userRepository, redisTemplate);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("doFilter passes through when no Authorization header is present")
    void testNoAuthorizationHeader() throws ServletException, IOException {
        when(request.getHeader("Authorization")).thenReturn(null);

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("doFilter authenticates successfully when valid Bearer token is provided")
    void testValidTokenAuthenticatesUser() throws ServletException, IOException {
        String token = jwtService.generateAccessToken("user123", "candidate@test.com", "USER", 1L);

        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("kestrelprep:cache:user:tokenver:candidate@test.com")).thenReturn("1");

        filter.doFilter(request, response, filterChain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("candidate@test.com", SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("doFilter falls back to MongoDB when Redis cache misses and refreshes cache with set()")
    void testCacheMissFallsBackToMongoAndRefreshesCache() throws ServletException, IOException {
        String token = jwtService.generateAccessToken("user123", "candidate@test.com", "USER", 1L);

        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("kestrelprep:cache:user:tokenver:candidate@test.com")).thenReturn(null);

        User user = new User();
        user.setId("user123");
        user.setEmail("candidate@test.com");
        user.setVerified(true);
        user.setTokenVersion(1L);
        when(userRepository.findByEmail("candidate@test.com")).thenReturn(user);

        filter.doFilter(request, response, filterChain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("candidate@test.com", SecurityContextHolder.getContext().getAuthentication().getPrincipal());

        // Verifies the fix: unconditional set() updates the cache with correct version
        verify(valueOperations).set(
                eq("kestrelprep:cache:user:tokenver:candidate@test.com"),
                eq("1"),
                eq(Duration.ofMinutes(5))
        );
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("doFilter rejects when tokenVersion in token does not match user in DB")
    void testTokenVersionMismatchRejectsAuth() throws ServletException, IOException {
        // Token has version 1
        String token = jwtService.generateAccessToken("user123", "candidate@test.com", "USER", 1L);

        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("kestrelprep:cache:user:tokenver:candidate@test.com")).thenReturn(null);

        // DB has version 2 (e.g. after logout-all)
        User user = new User();
        user.setId("user123");
        user.setEmail("candidate@test.com");
        user.setVerified(true);
        user.setTokenVersion(2L);
        when(userRepository.findByEmail("candidate@test.com")).thenReturn(user);

        filter.doFilter(request, response, filterChain);

        // Must NOT authenticate
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }
}
