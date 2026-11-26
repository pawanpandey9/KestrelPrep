package com.kestrelprep.kestrelprep_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kestrelprep.kestrelprep_backend.dto.ApiResponse;
import com.kestrelprep.kestrelprep_backend.dto.LoginResponse;
import com.kestrelprep.kestrelprep_backend.dto.ResetPasswordRequest;
import com.kestrelprep.kestrelprep_backend.kafka.EmailEventProducer;
import com.kestrelprep.kestrelprep_backend.model.RefreshToken;
import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.redis.RateLimitService;
import com.kestrelprep.kestrelprep_backend.redis.RedisAuthService;
import com.kestrelprep.kestrelprep_backend.redis.RedisConfig;
import com.kestrelprep.kestrelprep_backend.repository.RefreshTokenRepository;
import com.kestrelprep.kestrelprep_backend.security.JwtService;
import com.kestrelprep.kestrelprep_backend.service.AuthService;
import com.kestrelprep.kestrelprep_backend.util.EmailUtils;
import com.kestrelprep.kestrelprep_backend.worker.EmailSenderProvider;
import com.kestrelprep.kestrelprep_backend.worker.EmailTemplateService;
import com.kestrelprep.kestrelprep_backend.worker.SmtpEmailSender;

import redis.embedded.RedisServer;

public class ForgotPasswordFlowIntegrationTest {

    public record CapturedEmail(String to, String from, String data) {}

    // Mock Mailpit SMTP server implementation
    private static class MockMailpitServer implements Runnable {
        private final ServerSocket serverSocket;
        private volatile boolean running = true;
        private final List<CapturedEmail> receivedEmails = new CopyOnWriteArrayList<>();

        public MockMailpitServer(int port) throws IOException {
            this.serverSocket = new ServerSocket(port);
        }

        public List<CapturedEmail> getReceivedEmails() {
            return receivedEmails;
        }

        public void clear() {
            receivedEmails.clear();
        }

        public void stop() {
            running = false;
            try {
                serverSocket.close();
            } catch (IOException ignored) {}
        }

        @Override
        public void run() {
            while (running) {
                try {
                    Socket socket = serverSocket.accept();
                    new Thread(() -> handleConnection(socket)).start();
                } catch (IOException e) {
                    if (!running) break;
                }
            }
        }

        private void handleConnection(Socket socket) {
            try (socket;
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

                out.print("220 localhost ESMTP MockMailpit ready\r\n");
                out.flush();

                String line;
                String currentFrom = null;
                List<String> currentRecipients = new ArrayList<>();
                StringBuilder currentData = new StringBuilder();
                boolean readingData = false;

                while ((line = in.readLine()) != null) {
                    if (readingData) {
                        if (line.equals(".")) {
                            readingData = false;
                            for (String recipient : currentRecipients) {
                                receivedEmails.add(new CapturedEmail(recipient, currentFrom, currentData.toString()));
                            }
                            currentRecipients.clear();
                            currentData.setLength(0);
                            out.print("250 OK: message queued\r\n");
                            out.flush();
                        } else {
                            currentData.append(line).append("\n");
                        }
                    } else {
                        String upper = line.toUpperCase();
                        if (upper.startsWith("HELO") || upper.startsWith("EHLO")) {
                            out.print("250-localhost\r\n250 8BITMIME\r\n");
                            out.flush();
                        } else if (upper.startsWith("MAIL FROM:")) {
                            currentFrom = line.substring(line.indexOf(':') + 1).replace("<", "").replace(">", "").trim();
                            out.print("250 OK\r\n");
                            out.flush();
                        } else if (upper.startsWith("RCPT TO:")) {
                            String rcpt = line.substring(line.indexOf(':') + 1).replace("<", "").replace(">", "").trim();
                            currentRecipients.add(rcpt);
                            out.print("250 OK\r\n");
                            out.flush();
                        } else if (upper.equals("DATA")) {
                            readingData = true;
                            out.print("354 Start mail input; end with <CRLF>.<CRLF>\r\n");
                            out.flush();
                        } else if (upper.startsWith("QUIT")) {
                            out.print("221 Bye\r\n");
                            out.flush();
                            break;
                        } else if (upper.startsWith("RSET")) {
                            currentRecipients.clear();
                            currentData.setLength(0);
                            out.print("250 OK\r\n");
                            out.flush();
                        } else {
                            out.print("250 OK\r\n");
                            out.flush();
                        }
                    }
                }
            } catch (IOException ignored) {}
        }
    }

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

    private static MockMailpitServer mockMailpit;
    private static int smtpPort = 1025;

    private final Map<String, User> userDatabase = new ConcurrentHashMap<>();
    private final Map<String, RefreshToken> refreshTokenDatabase = new ConcurrentHashMap<>();

    private UserRepository mockUserRepository;
    private RefreshTokenRepository mockRefreshTokenRepository;
    private MongoTemplate mockMongoTemplate;
    private EmailTemplateService emailTemplateService;
    private EmailSenderProvider smtpSender;
    private EmailEventProducer emailEventProducer;
    private AuthService authService;

    @BeforeAll
    static void startServers() throws Exception {
        // 1. Start embedded Redis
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

        // 2. Start mock Mailpit on port 1025
        mockMailpit = new MockMailpitServer(smtpPort);
        new Thread(mockMailpit).start();
    }

    @AfterAll
    static void stopServers() throws Exception {
        if (mockMailpit != null) {
            mockMailpit.stop();
        }
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
        if (redisServer != null) {
            redisServer.stop();
        }
    }

    @BeforeEach
    void setUp() {
        var connection = connectionFactory.getConnection();
        connection.serverCommands().flushDb();
        connection.close();

        userDatabase.clear();
        refreshTokenDatabase.clear();
        mockMailpit.clear();

        mockUserRepository = mock(UserRepository.class);
        mockRefreshTokenRepository = mock(RefreshTokenRepository.class);
        mockMongoTemplate = mock(MongoTemplate.class);

        // Configure JavaMailSender pointing to mock Mailpit
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost("localhost");
        mailSender.setPort(smtpPort);
        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.smtp.auth", "false");
        props.put("mail.smtp.starttls.enable", "false");

        smtpSender = new SmtpEmailSender(mailSender);
        ReflectionTestUtils.setField(smtpSender, "configuredFromAddress", "noreply@kestrelprep.com");

        emailTemplateService = new EmailTemplateService();
        ReflectionTestUtils.setField(emailTemplateService, "frontendUrl", "http://localhost:5173");

        emailEventProducer = new EmailEventProducer(
                emailTemplateService,
                smtpSender
        );

        // Wire mock repositories
        when(mockUserRepository.findByEmail(any(String.class))).thenAnswer((Answer<User>) invocation -> {
            String email = EmailUtils.normalize(invocation.getArgument(0));
            return userDatabase.get(email);
        });

        when(mockUserRepository.save(any(User.class))).thenAnswer((Answer<User>) invocation -> {
            User u = invocation.getArgument(0);
            if (u.getId() == null) {
                u.setId("user-" + System.nanoTime());
            }
            userDatabase.put(EmailUtils.normalize(u.getEmail()), u);
            return u;
        });

        when(mockMongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), any()))
                .thenAnswer((Answer<User>) invocation -> {
                    Query q = invocation.getArgument(0);
                    Update u = invocation.getArgument(1);

                    String email = null;
                    if (q.getQueryObject().containsKey("email")) {
                        email = (String) q.getQueryObject().get("email");
                    }
                    if (email == null) return null;

                    User existing = userDatabase.get(EmailUtils.normalize(email));
                    if (existing == null) return null;

                    if (u.getUpdateObject().containsKey("$set")) {
                        org.bson.Document setDoc = (org.bson.Document) u.getUpdateObject().get("$set");
                        if (setDoc.containsKey("password")) existing.setPassword(setDoc.getString("password"));
                        if (setDoc.containsKey("is_verified")) existing.setVerified(setDoc.getBoolean("is_verified"));
                        if (setDoc.containsKey("emailVerified")) existing.setVerified(setDoc.getBoolean("emailVerified"));
                    }
                    if (u.getUpdateObject().containsKey("$inc")) {
                        org.bson.Document incDoc = (org.bson.Document) u.getUpdateObject().get("$inc");
                        if (incDoc.containsKey("token_version")) {
                            long inc = ((Number) incDoc.get("token_version")).longValue();
                            existing.setTokenVersion(existing.getTokenVersion() + inc);
                        }
                    }
                    return existing;
                });

        when(mockRefreshTokenRepository.save(any(RefreshToken.class))).thenAnswer((Answer<RefreshToken>) invocation -> {
            RefreshToken rt = invocation.getArgument(0);
            refreshTokenDatabase.put(rt.getTokenHash(), rt);
            return rt;
        });

        when(mockRefreshTokenRepository.findByTokenHash(any(String.class))).thenAnswer((Answer<Optional<RefreshToken>>) invocation -> {
            String hash = invocation.getArgument(0);
            return Optional.ofNullable(refreshTokenDatabase.get(hash));
        });

        authService = new AuthService(
                mockUserRepository,
                mockRefreshTokenRepository,
                redisAuthService,
                rateLimitService,
                emailEventProducer,
                jwtService,
                passwordEncoder,
                mockMongoTemplate,
                redisTemplate
        );
    }

    @Test
    @DisplayName("End-to-End Test: 2 users reset password, verify email delivery to each address, token consumption, single-use, unknown email")
    void testFullForgotPasswordFlow() throws Exception {
        String clientIp = "127.0.0.1";

        // Step 1: Register 2 verified users with different emails
        User alice = new User("alice-id-1", "alice@example.com", passwordEncoder.encode("AliceOldPass123!"), "Alice", true, 1L);
        userDatabase.put("alice@example.com", alice);

        User bob = new User("bob-id-2", "bob@example.com", passwordEncoder.encode("BobOldPass123!"), "Bob", true, 1L);
        userDatabase.put("bob@example.com", bob);

        // Step 2: Request reset for Alice and Bob
        ApiResponse<Void> aliceResetResp = authService.forgotPassword("alice@example.com", clientIp);
        assertEquals("If an account exists, a reset link has been sent.", aliceResetResp.getMessage());

        ApiResponse<Void> bobResetResp = authService.forgotPassword("bob@example.com", clientIp);
        assertEquals("If an account exists, a reset link has been sent.", bobResetResp.getMessage());

        // Step 3: Confirm each email arrives at its own address
        List<CapturedEmail> emails = mockMailpit.getReceivedEmails();
        assertEquals(2, emails.size(), "Two reset emails must have arrived");

        CapturedEmail aliceEmail = emails.stream()
                .filter(e -> "alice@example.com".equalsIgnoreCase(e.to()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Email for Alice was not received"));

        CapturedEmail bobEmail = emails.stream()
                .filter(e -> "bob@example.com".equalsIgnoreCase(e.to()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Email for Bob was not received"));

        // Verify email contents
        assertTrue(aliceEmail.data().contains("Reset Password"), "Alice's email should contain Reset Password button");
        assertTrue(aliceEmail.data().contains("15 minutes"), "Alice's email should mention 15 minutes expiration");
        assertTrue(aliceEmail.data().contains("ignore this email"), "Alice's email should mention ignoring email");
        assertTrue(aliceEmail.data().contains("http://localhost:5173/reset-password?token="));

        assertTrue(bobEmail.data().contains("Reset Password"), "Bob's email should contain Reset Password button");
        assertTrue(bobEmail.data().contains("15 minutes"), "Bob's email should mention 15 minutes expiration");

        // Extract reset token for Alice from the email link
        Pattern tokenPattern = Pattern.compile("token=([a-f0-9]{64})");
        Matcher aliceMatcher = tokenPattern.matcher(aliceEmail.data());
        assertTrue(aliceMatcher.find(), "Alice reset token should be present in link");
        String aliceToken = aliceMatcher.group(1);

        Matcher bobMatcher = tokenPattern.matcher(bobEmail.data());
        assertTrue(bobMatcher.find(), "Bob reset token should be present in link");
        String bobToken = bobMatcher.group(1);
        assertNotEquals(aliceToken, bobToken, "Each user must receive a unique 256-bit reset token");

        // Step 4: Validate password policy before token consumption (weak password doesn't burn token)
        assertThrows(IllegalArgumentException.class, () ->
                authService.resetPassword(new ResetPasswordRequest(aliceToken, "weak")));
        
        // Token must still be valid after a rejected weak password attempt!
        // Reset Alice's password with a strong password (min 10 chars, max 72 bytes)
        String newAlicePassword = "AliceBrandNewPass2026!";
        ApiResponse<Void> resetOk = authService.resetPassword(new ResetPasswordRequest(aliceToken, newAlicePassword));
        assertEquals("Password updated successfully. You can now log in.", resetOk.getMessage());

        // Step 5: Confirm old password fails, new one works
        assertThrows(ResponseStatusException.class, () ->
                authService.login("alice@example.com", "AliceOldPass123!", clientIp, "Mozilla/5.0"),
                "Old password must fail");

        LoginResponse loginResp = authService.login("alice@example.com", newAlicePassword, clientIp, "Mozilla/5.0");
        assertNotNull(loginResp);
        assertNotNull(loginResp.getToken());
        assertNotNull(loginResp.getRefreshToken());

        // Step 6: Confirm the link CANNOT be used twice (single-use)
        ResponseStatusException reuseEx = assertThrows(ResponseStatusException.class, () ->
                authService.resetPassword(new ResetPasswordRequest(aliceToken, "AnotherNewPassword123!")));
        assertEquals(HttpStatus.BAD_REQUEST, reuseEx.getStatusCode());
        assertTrue(reuseEx.getReason().contains("invalid or has expired"));

        // Step 7: Confirm the "password changed" notification email arrived
        List<CapturedEmail> allEmails = mockMailpit.getReceivedEmails();
        assertEquals(3, allEmails.size(), "3 emails total: 2 resets + 1 password changed notice");
        CapturedEmail changedNotice = allEmails.get(2);
        assertEquals("alice@example.com", changedNotice.to());
        assertTrue(changedNotice.data().contains("Password Changed Successfully") || changedNotice.data().contains("Security Notice"));

        // Step 8: Request reset for an unknown email
        mockMailpit.clear();
        ApiResponse<Void> unknownResp = authService.forgotPassword("nonexistent-user@example.com", clientIp);
        assertEquals("If an account exists, a reset link has been sent.", unknownResp.getMessage(),
                "Response for unknown email must be identical");
        assertEquals(0, mockMailpit.getReceivedEmails().size(),
                "No email should be dispatched for an unknown address");

        // Step 9: Request reset for an unverified user -> sends signup OTP, never reset link
        User unverifiedUser = new User("charlie-id-3", "charlie@example.com", passwordEncoder.encode("Pass123456!"), "Charlie", false, 1L);
        userDatabase.put("charlie@example.com", unverifiedUser);
        unverifiedUser.setVerified(false);
        userDatabase.put("charlie@example.com", unverifiedUser);

        ApiResponse<Void> unverifiedResp = authService.forgotPassword("charlie@example.com", clientIp);
        assertEquals("If an account exists, a reset link has been sent.", unverifiedResp.getMessage());

        List<CapturedEmail> charlieEmails = mockMailpit.getReceivedEmails();
        assertEquals(1, charlieEmails.size(), "Unverified user receives signup verification email");
        CapturedEmail charlieEmail = charlieEmails.getFirst();
        assertEquals("charlie@example.com", charlieEmail.to());
        assertTrue(charlieEmail.data().contains("verification code"), "Must send verification code");
        assertFalse(charlieEmail.data().contains("/reset-password?token="), "Must NEVER send reset link to unverified user");
    }
}
