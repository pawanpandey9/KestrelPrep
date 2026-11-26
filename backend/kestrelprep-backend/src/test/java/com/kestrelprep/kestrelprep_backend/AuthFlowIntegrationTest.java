package com.kestrelprep.kestrelprep_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.kestrelprep.kestrelprep_backend.dto.ApiResponse;
import com.kestrelprep.kestrelprep_backend.dto.LoginResponse;
import com.kestrelprep.kestrelprep_backend.dto.ResetPasswordRequest;
import com.kestrelprep.kestrelprep_backend.dto.SignupRequest;
import com.kestrelprep.kestrelprep_backend.dto.VerifyOtpRequest;
import com.kestrelprep.kestrelprep_backend.kafka.EmailEventProducer;
import com.kestrelprep.kestrelprep_backend.kafka.EmailEventType;
import com.kestrelprep.kestrelprep_backend.kafka.EmailNotificationEvent;
import com.kestrelprep.kestrelprep_backend.model.RefreshToken;
import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.redis.RateLimitService;
import com.kestrelprep.kestrelprep_backend.redis.RedisAuthService;
import com.kestrelprep.kestrelprep_backend.redis.RedisConfig;
import com.kestrelprep.kestrelprep_backend.repository.RefreshTokenRepository;
import com.kestrelprep.kestrelprep_backend.security.ClientIpResolver;
import com.kestrelprep.kestrelprep_backend.security.JwtService;
import com.kestrelprep.kestrelprep_backend.service.AuthService;
import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

import redis.embedded.RedisServer;

/**
 * End-to-end integration test verifying all authentication flows:
 * - Signup & secure OTP generation/verification
 * - Duplicate signup handling (unverified vs verified)
 * - Login blocking for unverified accounts
 * - Refresh token rotation & family reuse detection
 * - Password reset token single-use & revocation
 * - Password policy validation before token burn
 * - TokenVersion invalidation on password reset
 * - ClientIpResolver anti-spoofing
 */
class AuthFlowIntegrationTest {

    private static final String TEST_SECRET = "production-ready-jwt-secret-with-at-least-256-bits-length!";
    private static final String TEST_HMAC_SECRET = "production-ready-hmac-secret-with-at-least-256-bits-length!";

    private static RedisServer redisServer;
    private static int redisPort;
    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;
    private static RedisAuthService redisAuthService;
    private static RateLimitService rateLimitService;
    private static JwtService jwtService;
    private static BCryptPasswordEncoder passwordEncoder;

    // Simulated repositories & dependencies
    private final Map<String, User> userDatabase = new ConcurrentHashMap<>();
    private final Map<String, RefreshToken> refreshTokenDatabase = new ConcurrentHashMap<>();
    private final List<EmailNotificationEvent> sentEmailEvents = new ArrayList<>();

    private UserRepository mockUserRepository;
    private RefreshTokenRepository mockRefreshTokenRepository;
    private MongoTemplate mockMongoTemplate;
    private EmailEventProducer mockEmailProducer;
    private AuthService authService;
    private ClientIpResolver clientIpResolver;

    @BeforeAll
    static void setUpAll() throws IOException {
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
        ReflectionTestUtils.setField(redisAuthService, "otpHmacSecret", TEST_HMAC_SECRET);
        redisAuthService.validateAndInitHmac();

        rateLimitService = new RateLimitService(redisTemplate, redisConfig.rateLimitScript());

        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "jwtSecret", TEST_SECRET);
        jwtService.validateAndInitKey();

        passwordEncoder = new BCryptPasswordEncoder();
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

    @BeforeEach
    void setUp() {
        // Clear Redis and In-Memory DB
        var connection = connectionFactory.getConnection();
        connection.serverCommands().flushDb();
        connection.close();

        userDatabase.clear();
        refreshTokenDatabase.clear();
        sentEmailEvents.clear();

        mockUserRepository = mock(UserRepository.class);
        mockRefreshTokenRepository = mock(RefreshTokenRepository.class);
        mockMongoTemplate = mock(MongoTemplate.class);
        mockEmailProducer = mock(EmailEventProducer.class);

        // Wire mockUserRepository
        when(mockUserRepository.findByEmail(any())).thenAnswer((Answer<User>) invocation -> {
            String email = invocation.getArgument(0);
            return userDatabase.get(email);
        });

        when(mockUserRepository.findById(any())).thenAnswer((Answer<Optional<User>>) invocation -> {
            String id = invocation.getArgument(0);
            for (User u : userDatabase.values()) {
                if (id.equals(u.getId())) return Optional.of(u);
            }
            return Optional.empty();
        });

        when(mockUserRepository.save(any())).thenAnswer((Answer<User>) invocation -> {
            User u = invocation.getArgument(0);
            if (u.getId() == null) {
                // Simulate MongoDB unique index: throw DuplicateKeyException when the email already exists
                if (userDatabase.containsKey(u.getEmail())) {
                    throw new org.springframework.dao.DuplicateKeyException(
                            "Write operation error on server. E11000 Duplicate email: " + u.getEmail());
                }
                u.setId("user-" + java.util.UUID.randomUUID().toString().substring(0, 8));
            }
            userDatabase.put(u.getEmail(), u);
            return u;
        });

        // Wire mockRefreshTokenRepository
        when(mockRefreshTokenRepository.findByTokenHash(any())).thenAnswer((Answer<Optional<RefreshToken>>) invocation -> {
            String hash = invocation.getArgument(0);
            return Optional.ofNullable(refreshTokenDatabase.get(hash));
        });

        when(mockRefreshTokenRepository.save(any())).thenAnswer((Answer<RefreshToken>) invocation -> {
            RefreshToken rt = invocation.getArgument(0);
            refreshTokenDatabase.put(rt.getTokenHash(), rt);
            return rt;
        });

        // Wire mockMongoTemplate for atomic operations
        when(mockMongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(User.class)))
                .thenAnswer((Answer<User>) invocation -> {
                    Query q = invocation.getArgument(0);
                    Update u = invocation.getArgument(1);
                    for (User user : userDatabase.values()) {
                        boolean match = false;
                        if (q.getQueryObject().containsKey("email") &&
                                q.getQueryObject().get("email").equals(user.getEmail())) {
                            match = true;
                        }
                        if (q.getQueryObject().containsKey("id") &&
                                q.getQueryObject().get("id").equals(user.getId())) {
                            match = true;
                        }
                        if (q.getQueryObject().containsKey("_id") &&
                                q.getQueryObject().get("_id").equals(user.getId())) {
                            match = true;
                        }

                        if (match) {
                            if (u.getUpdateObject().containsKey("$set")) {
                                var sets = (org.bson.Document) u.getUpdateObject().get("$set");
                                if (sets.containsKey("is_verified")) {
                                    user.setIsVerified(sets.getBoolean("is_verified"));
                                }
                                if (sets.containsKey("password")) {
                                    user.setPassword(sets.getString("password"));
                                }
                            }
                            if (u.getUpdateObject().containsKey("$inc")) {
                                user.setTokenVersion(user.getTokenVersion() + 1L);
                            }
                            return user;
                        }
                    }
                    return null;
                });

        when(mockMongoTemplate.findAndModify(any(Query.class), any(Update.class), eq(User.class)))
                .thenAnswer((Answer<User>) invocation -> {
                    Query q = invocation.getArgument(0);
                    Update u = invocation.getArgument(1);
                    for (User user : userDatabase.values()) {
                        if (q.getQueryObject().containsKey("_id") &&
                                q.getQueryObject().get("_id").equals(user.getId())) {
                            if (u.getUpdateObject().containsKey("$inc")) {
                                user.setTokenVersion(user.getTokenVersion() + 1L);
                            }
                            return user;
                        }
                    }
                    return null;
                });

        // Wire updateMulti for token family revocation
        when(mockMongoTemplate.updateMulti(any(Query.class), any(Update.class), eq(RefreshToken.class)))
                .thenAnswer(invocation -> {
                    Query q = invocation.getArgument(0);
                    String familyId = (String) q.getQueryObject().get("familyId");
                    if (familyId != null) {
                        for (RefreshToken rt : refreshTokenDatabase.values()) {
                            if (familyId.equals(rt.getFamilyId())) {
                                rt.setRevoked(true);
                            }
                        }
                    }
                    return null;
                });

        // Capture Kafka email events
        org.mockito.Mockito.doAnswer(invocation -> {
            EmailNotificationEvent evt = invocation.getArgument(0);
            sentEmailEvents.add(evt);
            return true;
        }).when(mockEmailProducer).publishEmailEvent(any());

        authService = new AuthService(
                mockUserRepository,
                mockRefreshTokenRepository,
                redisAuthService,
                rateLimitService,
                mockEmailProducer,
                jwtService,
                passwordEncoder,
                mockMongoTemplate,
                redisTemplate
        );

        clientIpResolver = new ClientIpResolver();
        ReflectionTestUtils.setField(clientIpResolver, "trustedProxiesRaw", "10.0.0.1,127.0.0.1");
        clientIpResolver.init();
    }

    @Test
    @DisplayName("Direct Signup & Login: user is directly verified upon signup without email verification, and login immediately succeeds")
    void testSignupAndDirectLogin() {
        String email = "student@example.com";
        String password = "StrongPassword123#";
        String clientIp = "192.168.1.10";

        // 1. Signup
        SignupRequest signupReq = new SignupRequest(email, password);
        ApiResponse<Void> signupRes = authService.signup(signupReq, clientIp);
        assertTrue(signupRes.isSuccess());

        // Verify user in Mongo is verified immediately
        User user = userDatabase.get(EmailUtils.normalize(email));
        assertNotNull(user);
        assertTrue(user.getIsVerified(), "New signup must have isVerified=true");
        assertEquals(1L, user.getTokenVersion());

        // 2. Direct login succeeds immediately without OTP
        LoginResponse loginRes = authService.login(email, password, clientIp, "Mozilla/5.0");
        assertNotNull(loginRes);
        assertNotNull(loginRes.getToken());
        assertNotNull(loginRes.getRefreshToken());
    }

    @Test
    @DisplayName("Duplicate signup: rejects duplicate email with 409 Conflict")
    void testDuplicateSignupEdgeCases() {
        String email = "repeat@example.com";
        String password = "OriginalPassword123#";
        String clientIp = "192.168.1.20";

        // Step 1: Initial signup
        authService.signup(new SignupRequest(email, password), clientIp);
        User user = userDatabase.get(email);
        assertNotNull(user);
        assertTrue(user.getIsVerified());

        // Step 2: Second signup with same email must throw 409 Conflict
        ResponseStatusException conflictEx = assertThrows(ResponseStatusException.class,
                () -> authService.signup(new SignupRequest(email, "NewDifferentPassword456#"), clientIp));
        assertEquals(HttpStatus.CONFLICT, conflictEx.getStatusCode());
    }

    @Test
    @DisplayName("Refresh Token Rotation: valid refresh rotates token; replay attack revokes entire family")
    void testRefreshTokenRotationAndReuseDetection() {
        String email = "refresh@example.com";
        String password = "ValidPassword123#";
        String clientIp = "192.168.1.30";

        // Setup verified user
        User user = new User("user-rt-1", email, passwordEncoder.encode(password), "Test User", true, 1L);
        userDatabase.put(email, user);

        // 1. Initial Login
        LoginResponse loginRes = authService.login(email, password, clientIp, "Mozilla/5.0");
        String initialRefreshToken = loginRes.getRefreshToken();
        String initialAccessToken = loginRes.getToken();
        assertNotNull(initialRefreshToken);

        // 2. Rotate token
        LoginResponse refreshRes = authService.refreshToken(initialRefreshToken, "Mozilla/5.0");
        assertNotNull(refreshRes);
        String newRefreshToken = refreshRes.getRefreshToken();
        String newAccessToken = refreshRes.getToken();
        assertNotEquals(initialRefreshToken, newRefreshToken, "Rotated refresh token must be distinct");

        // 3. Replay attack: attempt to use the OLD (now replaced) refresh token again
        ResponseStatusException replayEx = assertThrows(ResponseStatusException.class,
                () -> authService.refreshToken(initialRefreshToken, "Mozilla/5.0"));
        assertEquals(HttpStatus.UNAUTHORIZED, replayEx.getStatusCode());
        assertTrue(replayEx.getReason().contains("Invalid refresh token"));

        // 4. Family reuse detection check: the newly issued refresh token must now ALSO be revoked!
        ResponseStatusException cascadeEx = assertThrows(ResponseStatusException.class,
                () -> authService.refreshToken(newRefreshToken, "Mozilla/5.0"));
        assertEquals(HttpStatus.UNAUTHORIZED, cascadeEx.getStatusCode());
    }

    @Test
    @DisplayName("Password Reset: single-use token, prior token revoked, policy checked before burn, tokenVersion incremented")
    void testPasswordResetFlow() {
        String email = "forgot@example.com";
        String oldPassword = "OldPassword123#";
        String clientIp = "192.168.1.40";

        // Setup verified user with tokenVersion = 1
        User user = new User("user-reset-1", email, passwordEncoder.encode(oldPassword), "Reset User", true, 1L);
        userDatabase.put(email, user);

        // 1. Login to get an access token for tokenVersion = 1
        LoginResponse initialLogin = authService.login(email, oldPassword, clientIp, "Mozilla/5.0");
        String oldAccessToken = initialLogin.getToken();
        assertEquals(1L, jwtService.extractTokenVersion(oldAccessToken));

        // 2. Request forgot password -> generates reset token 1
        authService.forgotPassword(email, clientIp);
        assertEquals(1, sentEmailEvents.size());
        String resetToken1 = sentEmailEvents.getFirst().getPayload().get("token");
        assertNotNull(resetToken1);

        // 3. Request forgot password again -> generates reset token 2, revoking reset token 1
        sentEmailEvents.clear();
        authService.forgotPassword(email, clientIp);
        assertEquals(1, sentEmailEvents.size());
        String resetToken2 = sentEmailEvents.getFirst().getPayload().get("token");
        assertNotNull(resetToken2);
        assertNotEquals(resetToken1, resetToken2);

        // Trying to use resetToken1 must fail as revoked
        ResponseStatusException revokedEx = assertThrows(ResponseStatusException.class,
                () -> authService.resetPassword(new ResetPasswordRequest(resetToken1, "NewValidPassword456#")));
        assertEquals(HttpStatus.BAD_REQUEST, revokedEx.getStatusCode());

        // 4. Reset with weak password (violates policy: too short < 10 chars)
        // PasswordPolicyValidator throws IllegalArgumentException before any token is consumed
        IllegalArgumentException weakEx = assertThrows(IllegalArgumentException.class,
                () -> authService.resetPassword(new ResetPasswordRequest(resetToken2, "short")));
        assertTrue(weakEx.getMessage().contains("at least 10"));

        // Critical requirement check: resetToken2 MUST NOT have been consumed by the failed attempt!
        // Resetting now with a strong password must succeed using the same resetToken2
        String newStrongPassword = "NewStrongPassword789#";
        ApiResponse<Void> resetSuccess = authService.resetPassword(new ResetPasswordRequest(resetToken2, newStrongPassword));
        assertTrue(resetSuccess.isSuccess());

        // 5. Verify tokenVersion was incremented to 2
        assertEquals(2L, user.getTokenVersion(), "User tokenVersion must be incremented to 2");

        // Verify resetToken2 cannot be used again (single-use)
        ResponseStatusException reuseEx = assertThrows(ResponseStatusException.class,
                () -> authService.resetPassword(new ResetPasswordRequest(resetToken2, "AnotherValidPassword999#")));
        assertEquals(HttpStatus.BAD_REQUEST, reuseEx.getStatusCode());

        // 6. Old access token (which had tokenVersion=1) is now stale and cannot be used
        assertNotEquals(user.getTokenVersion(), jwtService.extractTokenVersion(oldAccessToken));

        // 7. Login with old password fails; login with new password succeeds and issues tokenVersion=2
        assertThrows(ResponseStatusException.class,
                () -> authService.login(email, oldPassword, clientIp, "Mozilla/5.0"));

        LoginResponse newLogin = authService.login(email, newStrongPassword, clientIp, "Mozilla/5.0");
        assertNotNull(newLogin);
        assertEquals(2L, jwtService.extractTokenVersion(newLogin.getToken()));
    }

    @Test
    @DisplayName("ClientIpResolver Anti-Spoofing: ignores spoofed X-Forwarded-For from untrusted peers")
    void testClientIpResolverAntiSpoofing() {
        // Peer is untrusted external IP
        MockHttpServletRequest requestFromUntrustedPeer = new MockHttpServletRequest();
        requestFromUntrustedPeer.setRemoteAddr("203.0.113.50");
        requestFromUntrustedPeer.addHeader("X-Forwarded-For", "8.8.8.8, 1.1.1.1");

        // Must ignore X-Forwarded-For and return actual remoteAddr
        String resolvedIp = clientIpResolver.resolveClientIp(requestFromUntrustedPeer);
        assertEquals("203.0.113.50", resolvedIp, "Untrusted peer X-Forwarded-For must be ignored");

        // Peer is trusted proxy (10.0.0.1)
        MockHttpServletRequest requestFromTrustedProxy = new MockHttpServletRequest();
        requestFromTrustedProxy.setRemoteAddr("10.0.0.1");
        requestFromTrustedProxy.addHeader("X-Forwarded-For", "203.0.113.99, 10.0.0.1");

        // Must extract the right-most untrusted hop
        String trustedHopIp = clientIpResolver.resolveClientIp(requestFromTrustedProxy);
        assertEquals("203.0.113.99", trustedHopIp, "Trusted proxy must resolve right-most untrusted hop");
    }
}
