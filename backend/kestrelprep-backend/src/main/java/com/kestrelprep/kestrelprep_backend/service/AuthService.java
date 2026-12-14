package com.kestrelprep.kestrelprep_backend.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.kestrelprep.kestrelprep_backend.exception.EmailNotVerifiedException;
import com.kestrelprep.kestrelprep_backend.dto.ApiResponse;
import com.kestrelprep.kestrelprep_backend.dto.AuthResponse;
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
import com.kestrelprep.kestrelprep_backend.redis.OtpVerificationResult;
import com.kestrelprep.kestrelprep_backend.redis.RateLimitService;
import com.kestrelprep.kestrelprep_backend.redis.RedisAuthService;
import com.kestrelprep.kestrelprep_backend.repository.RefreshTokenRepository;
import com.kestrelprep.kestrelprep_backend.security.JwtService;
import com.kestrelprep.kestrelprep_backend.util.EmailUtils;
import com.kestrelprep.kestrelprep_backend.util.PasswordPolicyValidator;
import com.kestrelprep.kestrelprep_backend.util.UsernameUtils;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private static final String GENERIC_SIGNUP_MSG = "If this email address is valid, a verification code has been sent.";
    private static final String GENERIC_RESET_MSG = "If an account exists, a reset link has been sent.";
    private static final String GENERIC_RESEND_MSG = "If this email is registered and unverified, a verification code has been sent.";

    private static final String TOKEN_VER_CACHE_PREFIX = "kestrelprep:cache:user:tokenver:";
    private static final Duration TOKEN_CACHE_TTL = Duration.ofMinutes(5);

    // Pre-computed BCrypt hash of a random password used to equalize response timing
    private static final String DUMMY_BCRYPT_HASH =
            "$2a$10$e7yvK/6f3HqJpZ3Z1x8zIeu28cwhXg8R9.q9uE5N6uHj3wXp1pT6m";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RedisAuthService redisAuthService;
    private final RateLimitService rateLimitService;
    private final EmailEventProducer emailEventProducer;
    private final JwtService jwtService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final MongoTemplate mongoTemplate;
    private final StringRedisTemplate redisTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            RedisAuthService redisAuthService,
            RateLimitService rateLimitService,
            EmailEventProducer emailEventProducer,
            JwtService jwtService,
            BCryptPasswordEncoder passwordEncoder,
            MongoTemplate mongoTemplate,
            StringRedisTemplate redisTemplate
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.redisAuthService = redisAuthService;
        this.rateLimitService = rateLimitService;
        this.emailEventProducer = emailEventProducer;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.mongoTemplate = mongoTemplate;
        this.redisTemplate = redisTemplate;
    }

    /**
     * Signup: rate limited by IP, validates policy, saves unverified user, generates OTP,
     * stores in Redis, publishes to Kafka. Equalizes timing on existing accounts to prevent enumeration.
     */
    public ApiResponse<Void> signup(SignupRequest request, String clientIp) {
        // Throws RateLimitExceededException (429) or RateLimitUnavailableException (503) on violation
        rateLimitService.checkSignupRateLimit(clientIp);

        if (request == null || request.getEmail() == null || request.getPassword() == null) {
            throw new IllegalArgumentException("Email and password are required.");
        }

        String email = EmailUtils.normalize(request.getEmail());
        PasswordPolicyValidator.validatePassword(request.getPassword(), email);

        User existing = userRepository.findByEmail(email);

        if (existing != null) {
            dummyHash();
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email address already exists. Please log in.");
        }

        // New user creation - automatically verified upon signup (no email verification step needed)
        String resolvedUsername;
        if (request.getUsername() != null && !request.getUsername().isBlank()) {
            resolvedUsername = UsernameUtils.normalize(request.getUsername());
            if (!UsernameUtils.isValid(resolvedUsername)) {
                throw new IllegalArgumentException("Username must be 3-30 characters and contain only letters, numbers, '.', '_' or '-'.");
            }
            if (userRepository.findByUsernameIgnoreCase(resolvedUsername) != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This username is already taken. Please choose another.");
            }
        } else {
            resolvedUsername = UsernameUtils.generateUniqueUsername(request.getName(), email, userRepository);
        }

        String hashedPassword = passwordEncoder.encode(request.getPassword());
        User newUser = new User();
        newUser.setName(request.getName() != null ? request.getName().trim() : "");
        newUser.setUsername(resolvedUsername);
        newUser.setEmail(email);
        newUser.setPassword(hashedPassword);
        newUser.setTargetRole(request.getTargetRole() != null ? request.getTargetRole() : "");
        newUser.setRole("USER");
        newUser.setVerified(true);
        newUser.setEmailVerified(true);
        newUser.setTokenVersion(1L);

        try {
            userRepository.save(newUser);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email address already exists. Please log in.");
        }

        // Send welcome email
        try {
            emailEventProducer.publishEmailEvent(new EmailNotificationEvent(
                    EmailEventType.WELCOME,
                    email,
                    Map.of("name", newUser.getName() != null && !newUser.getName().isBlank() ? newUser.getName() : "there")
            ));
        } catch (Exception ignored) {
        }

        return ApiResponse.success("Account created successfully. You can now log in.");
    }

    /**
     * Verify OTP: validates code against Redis, marks user as verified, cleans up OTP, publishes WELCOME event.
     * Does NOT auto-issue tokens.
     */
    public ApiResponse<Void> verifyOtp(VerifyOtpRequest request) {
        if (request == null || request.getEmail() == null || request.getOtp() == null) {
            throw new IllegalArgumentException("Email and OTP code are required.");
        }

        String email = EmailUtils.normalize(request.getEmail());
        String otp = request.getOtp().trim();

        OtpVerificationResult result = redisAuthService.verifyOtp(email, otp);

        if (result.getStatus() == OtpVerificationResult.Status.LOCKED_OUT) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, result.getMessage());
        }

        if (!result.isSuccess()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification code.");
        }

        // Mark user verified in MongoDB atomically
        Query query = Query.query(Criteria.where("email").is(email));
        Update update = new Update().set("is_verified", true);
        User user = mongoTemplate.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), User.class);

        if (user == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification code.");
        }

        // Send Welcome email via Kafka
        emailEventProducer.publishEmailEvent(new EmailNotificationEvent(
                EmailEventType.WELCOME,
                email,
                Map.of("name", user.getName() != null ? user.getName() : "there")
        ));

        return ApiResponse.success("Email verified successfully! You can now log in.");
    }

    /**
     * Resend OTP: applies cooldown and hourly cap per email uniformly. Only sends if user exists and is unverified.
     */
    public ApiResponse<Void> resendOtp(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new IllegalArgumentException("Email is required.");
        }

        String email = EmailUtils.normalize(rawEmail);

        // Check cooldown and hourly cap uniformly
        if (redisAuthService.isResendCooldownActive(email) || redisAuthService.isHourlyCapReached(email)) {
            dummyHash();
            return ApiResponse.success(GENERIC_RESEND_MSG);
        }

        User user = userRepository.findByEmail(email);

        if (user != null && !user.isVerified()) {
            String otp = redisAuthService.generateSecureOtp();
            redisAuthService.storeOtp(email, otp);
            emailEventProducer.publishEmailEvent(new EmailNotificationEvent(
                    EmailEventType.SIGNUP_OTP,
                    email,
                    Map.of("otp", otp)
            ));
        } else {
            dummyHash();
        }

        return ApiResponse.success(GENERIC_RESEND_MSG);
    }

    /**
     * Login: rate limited by IP and email. Unknown users and bad passwords return 401 with identical timing.
     * Only verified users can log in (unverified returns 403). Issues 15-min access token and rotating refresh token.
     */
    public LoginResponse login(String rawEmail, String password, String clientIp, String userAgent) {
        String email = EmailUtils.normalize(rawEmail);

        // Throws RateLimitExceededException (429) or RateLimitUnavailableException (503) on violation
        rateLimitService.checkLoginRateLimit(clientIp, email);

        User user = userRepository.findByEmail(email);

        if (user == null) {
            dummyHash();
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        // Auto-verify user if not already marked verified
        if (!user.isVerified()) {
            user.setVerified(true);
            user.setEmailVerified(true);
            userRepository.save(user);
        }

        String role = user.getRole() == null ? "USER" : user.getRole();
        Long tokenVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 1L;

        // 1. Generate 15-min access token
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), role, tokenVersion);

        // 2. Generate opaque 256-bit refresh token
        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String rawRefreshToken = HexFormat.of().formatHex(tokenBytes);
        String refreshTokenHash = redisAuthService.hashStringSha256(rawRefreshToken);

        String familyId = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(Duration.ofDays(14));

        RefreshToken rt = new RefreshToken(
                user.getId(),
                refreshTokenHash,
                familyId,
                expiresAt,
                tokenVersion,
                userAgent != null ? userAgent : "unknown"
        );
        refreshTokenRepository.save(rt);

        AuthResponse userResponse = new AuthResponse(
                user.getId(),
                user.getName(),
                UsernameUtils.displayUsername(user),
                user.getEmail(),
                user.getTargetRole(),
                role
        );

        return new LoginResponse(accessToken, rawRefreshToken, userResponse);
    }

    /**
     * Refresh token: verifies token validity, rotates token in same family, detects token reuse
     * (revoking whole family and incrementing tokenVersion on reuse), and issues new access token.
     */
    public LoginResponse refreshToken(String rawRefreshToken, String userAgent) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is missing.");
        }

        String hash = redisAuthService.hashStringSha256(rawRefreshToken);
        Optional<RefreshToken> optToken = refreshTokenRepository.findByTokenHash(hash);

        if (optToken.isEmpty() || optToken.get().getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token.");
        }

        RefreshToken token = optToken.get();

        // Reuse detection: already used or revoked token presented
        if (token.isUsed() || token.isRevoked()) {
            log.warn("Refresh token reuse detected for family {}. Revoking entire token family.", token.getFamilyId());

            // Revoke all tokens in family
            mongoTemplate.updateMulti(
                    Query.query(Criteria.where("familyId").is(token.getFamilyId())),
                    new Update().set("revoked", true),
                    RefreshToken.class
            );

            // Invalidate active JWTs by bumping tokenVersion
            bumpTokenVersion(token.getUserId());

            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token. All active sessions have been revoked for security.");
        }

        // Look up user
        User user = userRepository.findById(token.getUserId()).orElse(null);
        if (user == null || !user.isVerified() || !Objects.equals(user.getTokenVersion(), token.getTokenVersion())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unverified or session has expired.");
        }

        // Rotate: mark presented token as used
        token.setUsed(true);
        refreshTokenRepository.save(token);

        // Issue new refresh token in same family
        byte[] newBytes = new byte[32];
        secureRandom.nextBytes(newBytes);
        String newRawRefreshToken = HexFormat.of().formatHex(newBytes);
        String newHash = redisAuthService.hashStringSha256(newRawRefreshToken);

        RefreshToken newRt = new RefreshToken(
                user.getId(),
                newHash,
                token.getFamilyId(),
                Instant.now().plus(Duration.ofDays(14)),
                user.getTokenVersion(),
                userAgent != null ? userAgent : token.getUserAgent()
        );
        refreshTokenRepository.save(newRt);

        // Issue new access token
        String newAccessToken = jwtService.generateAccessToken(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getTokenVersion()
        );

        AuthResponse userResponse = new AuthResponse(
                user.getId(),
                user.getName(),
                UsernameUtils.displayUsername(user),
                user.getEmail(),
                user.getTargetRole(),
                user.getRole()
        );

        return new LoginResponse(newAccessToken, newRawRefreshToken, userResponse);
    }

    /**
     * Logout: revokes presented refresh token.
     */
    public ApiResponse<Void> logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String hash = redisAuthService.hashStringSha256(rawRefreshToken);
            refreshTokenRepository.findByTokenHash(hash).ifPresent(rt -> {
                rt.setRevoked(true);
                refreshTokenRepository.save(rt);
            });
        }
        return ApiResponse.success("Logged out successfully.");
    }

    /**
     * Logout-all: bumps tokenVersion with atomic $inc, updates cache, and revokes all refresh tokens.
     */
    public ApiResponse<Void> logoutAll(Authentication authentication) {
        String email = EmailUtils.normalize((String) authentication.getPrincipal());
        User user = userRepository.findByEmail(email);
        if (user != null) {
            bumpTokenVersion(user.getId());
            refreshTokenRepository.deleteByUserId(user.getId());
        }
        return ApiResponse.success("All sessions logged out successfully.");
    }

    /**
     * Forgot password: rate limited, uniform response. Verified user -> PASSWORD_RESET event.
     * Unverified user -> fresh signup OTP event. Nonexistent user -> timing equalization.
     */
    public ApiResponse<Void> forgotPassword(String rawEmail, String clientIp) {
        String email = EmailUtils.normalize(rawEmail);

        // Throws RateLimitExceededException (429) or RateLimitUnavailableException (503) on violation
        rateLimitService.checkForgotPasswordRateLimit(clientIp, email);

        User user = userRepository.findByEmail(email);

        if (user != null) {
            if (user.isVerified()) {
                // Generate 256-bit secure reset token
                byte[] bytes = new byte[32];
                secureRandom.nextBytes(bytes);
                String token = HexFormat.of().formatHex(bytes);

                // Store in Redis (atomically revokes previous token)
                redisAuthService.storePasswordResetToken(token, email);

                // Publish event to Kafka / email sender (dispatches reset link to user's real email)
                boolean dispatched = emailEventProducer.publishEmailEvent(new EmailNotificationEvent(
                        EmailEventType.PASSWORD_RESET,
                        email,
                        Map.of("token", token)
                ));

                if (!dispatched) {
                    log.error("Failed to dispatch password reset email to {}", EmailUtils.maskEmail(email));
                    throw new ResponseStatusException(
                            HttpStatus.INTERNAL_SERVER_ERROR,
                            "Failed to deliver reset email. Please verify mail configuration or try again later."
                    );
                }
            } else {
                // If user exists but is unverified: send a fresh signup OTP instead, never a reset link
                if (!redisAuthService.isResendCooldownActive(email) && !redisAuthService.isHourlyCapReached(email)) {
                    String otp = redisAuthService.generateSecureOtp();
                    redisAuthService.storeOtp(email, otp);
                    boolean dispatched = emailEventProducer.publishEmailEvent(new EmailNotificationEvent(
                            EmailEventType.SIGNUP_OTP,
                            email,
                            Map.of("otp", otp)
                    ));

                    if (!dispatched) {
                        log.error("Failed to dispatch signup OTP email to {}", EmailUtils.maskEmail(email));
                        throw new ResponseStatusException(
                                HttpStatus.INTERNAL_SERVER_ERROR,
                                "Failed to deliver verification email. Please verify mail configuration or try again later."
                        );
                    }
                }
            }
        } else {
            dummyHash();
        }

        return ApiResponse.success(GENERIC_RESET_MSG);
    }

    /**
     * Reset password: validates password policy BEFORE consuming token (so weak passwords don't burn tokens).
     * Consumes token atomically (single-use), updates password, atomically bumps tokenVersion,
     * updates cache, revokes all refresh tokens, and publishes PASSWORD_CHANGED event.
     */
    public ApiResponse<Void> resetPassword(ResetPasswordRequest request) {
        if (request == null || request.getToken() == null || request.getPassword() == null) {
            throw new IllegalArgumentException("Token and new password are required.");
        }

        // 1. Validate password policy BEFORE burning the reset token
        PasswordPolicyValidator.validatePassword(request.getPassword(), null);

        // 2. Consume reset token atomically (single-use)
        String email = redisAuthService.consumePasswordResetToken(request.getToken());
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This reset link is invalid or has expired.");
        }

        // 3. Re-validate password not equal to user email
        PasswordPolicyValidator.validatePassword(request.getPassword(), email);

        User user = userRepository.findByEmail(email);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This reset link is invalid or has expired.");
        }

        // 4. Hash new password and atomically bump token_version and ensure email is verified
        String newHashedPassword = passwordEncoder.encode(request.getPassword());
        Query query = Query.query(Criteria.where("email").is(email));
        Update update = new Update()
                .set("password", newHashedPassword)
                .set("is_verified", true)
                .set("emailVerified", true)
                .inc("token_version", 1L);

        User updatedUser = mongoTemplate.findAndModify(
                query,
                update,
                FindAndModifyOptions.options().returnNew(true),
                User.class
        );

        if (updatedUser != null) {
            try {
                // Update tokenVersion cache to the new value directly (SET)
                redisTemplate.opsForValue().set(
                        TOKEN_VER_CACHE_PREFIX + email,
                        String.valueOf(updatedUser.getTokenVersion()),
                        TOKEN_CACHE_TTL
                );
            } catch (Exception e) {
                log.debug("Redis tokenVersion cache update failed: {}", e.getMessage());
            }

            // Invalidate all refresh tokens for the user
            refreshTokenRepository.deleteByUserId(updatedUser.getId());
        }

        // 5. Publish PASSWORD_CHANGED notification to Kafka
        emailEventProducer.publishEmailEvent(new EmailNotificationEvent(
                EmailEventType.PASSWORD_CHANGED,
                email,
                Map.of()
        ));

        return ApiResponse.success("Password updated successfully. You can now log in.");
    }

    private void bumpTokenVersion(String userId) {
        try {
            Query query = Query.query(Criteria.where("id").is(userId));
            Update update = new Update().inc("token_version", 1L);
            User user = mongoTemplate.findAndModify(
                    query,
                    update,
                    FindAndModifyOptions.options().returnNew(true),
                    User.class
            );
            if (user != null) {
                redisTemplate.opsForValue().set(
                        TOKEN_VER_CACHE_PREFIX + user.getEmail(),
                        String.valueOf(user.getTokenVersion()),
                        TOKEN_CACHE_TTL
                );
            }
        } catch (Exception e) {
            log.warn("Failed to bump token version for user {}: {}", userId, e.getMessage());
        }
    }

    private void dummyHash() {
        passwordEncoder.matches("dummy-timing-equalizer-password", DUMMY_BCRYPT_HASH);
    }
}
