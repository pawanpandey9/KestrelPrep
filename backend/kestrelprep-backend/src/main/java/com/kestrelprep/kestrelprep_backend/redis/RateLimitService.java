package com.kestrelprep.kestrelprep_backend.redis;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);
    private static final String PREFIX = "kestrelprep:ratelimit:";

    @Value("${ratelimit.login.ip.max:10}")                  private int loginIpMax = 10;
    @Value("${ratelimit.login.ip.window-seconds:60}")       private long loginIpWindow = 60;
    @Value("${ratelimit.login.email.max:5}")                private int loginEmailMax = 5;
    @Value("${ratelimit.login.email.window-seconds:60}")    private long loginEmailWindow = 60;
    @Value("${ratelimit.signup.ip.max:5}")                  private int signupIpMax = 5;
    @Value("${ratelimit.signup.ip.window-seconds:60}")      private long signupIpWindow = 60;
    @Value("${ratelimit.forgot.ip.max:10}")                 private int forgotIpMax = 10;
    @Value("${ratelimit.forgot.ip.window-seconds:900}")     private long forgotIpWindow = 900;
    @Value("${ratelimit.forgot.email.max:3}")               private int forgotEmailMax = 3;
    @Value("${ratelimit.forgot.email.window-seconds:900}")  private long forgotEmailWindow = 900;

    private final StringRedisTemplate redisTemplate;
    private final RedisScript<Long> rateLimitScript;

    public RateLimitService(StringRedisTemplate redisTemplate, RedisScript<Long> rateLimitScript) {
        this.redisTemplate = redisTemplate;
        this.rateLimitScript = rateLimitScript;
    }

    /** Throws 429 exception when over the limit, falls open with warning when Redis fails. Returns normally if allowed. */
    private void enforce(String name, String key, int limit, long windowSeconds) {
        Long count;
        try {
            count = redisTemplate.execute(rateLimitScript, List.of(key), String.valueOf(windowSeconds));
        } catch (Exception e) {
            log.warn("Rate limiter Redis call failed ({}). Permitting request in fallback mode.", e.getClass().getSimpleName());
            return;
        }
        if (count == null) {
            return;
        }
        if (count > limit) {
            long retryAfter = retryAfterSeconds(key, windowSeconds);
            log.warn("Rate limit hit: limiter={} count={} max={} retryAfter={}s", name, count, limit, retryAfter);
            throw new RateLimitExceededException(retryAfter);
        }
    }

    private long retryAfterSeconds(String key, long windowSeconds) {
        try {
            Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            if (ttl == null || ttl < 0) {
                // Key without a TTL would block forever: heal it.
                redisTemplate.expire(key, windowSeconds, TimeUnit.SECONDS);
                return windowSeconds;
            }
            return ttl;
        } catch (Exception e) {
            return windowSeconds;
        }
    }

    public void checkLoginRateLimit(String ip, String email) {
        enforce("login-ip", PREFIX + "login:ip:" + sanitizeKey(ip), loginIpMax, loginIpWindow);
        enforce("login-email", PREFIX + "login:email:" + EmailUtils.normalize(email), loginEmailMax, loginEmailWindow);
    }

    public void checkSignupRateLimit(String ip) {
        enforce("signup-ip", PREFIX + "signup:ip:" + sanitizeKey(ip), signupIpMax, signupIpWindow);
    }

    public void checkForgotPasswordRateLimit(String ip, String email) {
        enforce("forgot-ip", PREFIX + "forgot:ip:" + sanitizeKey(ip), forgotIpMax, forgotIpWindow);
        enforce("forgot-email", PREFIX + "forgot:email:" + EmailUtils.normalize(email), forgotEmailMax, forgotEmailWindow);
    }

    private String sanitizeKey(String raw) {
        return (raw == null || raw.isBlank()) ? "unresolved" : raw.trim().replace(":", "_");
    }
}