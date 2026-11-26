package com.kestrelprep.kestrelprep_backend.redis;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

@Configuration
public class RedisConfig {

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    /**
     * Atomic rate-limiting script: INCR key and set EXPIRE if first hit.
     */
    @Bean
    public RedisScript<Long> rateLimitScript() {
        String script = """
                local current = redis.call('INCR', KEYS[1])
                if current == 1 or redis.call('TTL', KEYS[1]) == -1 then
                    redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
                end
                return current
                """;
        return new DefaultRedisScript<>(script, Long.class);
    }

    /**
     * Atomic failed OTP attempt counter with automatic lockout trigger and OTP cleanup.
     * KEYS[1] = attempts key
     * KEYS[2] = lockout key
     * KEYS[3] = otp key
     * ARGV[1] = lockout/attempts TTL in seconds (e.g. 900)
     */
    @Bean
    public RedisScript<Long> verifyFailedAttemptScript() {
        String script = """
                local attempts = redis.call('INCR', KEYS[1])
                if attempts == 1 then
                    redis.call('EXPIRE', KEYS[1], ARGV[1])
                end
                if attempts >= 5 then
                    redis.call('SET', KEYS[2], 'locked', 'EX', ARGV[1])
                    redis.call('DEL', KEYS[3])
                end
                return attempts
                """;
        return new DefaultRedisScript<>(script, Long.class);
    }

    /**
     * Atomic store reset token with revocation of older outstanding token.
     * KEYS[1] = reset:user:{email}
     * KEYS[2] = reset:{hash}
     * ARGV[1] = newHash
     * ARGV[2] = ttlSeconds (e.g. 900)
     * ARGV[3] = email
     */
    @Bean
    public RedisScript<Long> storeResetTokenScript() {
        String script = """
                local oldHash = redis.call('GET', KEYS[1])
                if oldHash then
                    redis.call('DEL', 'kestrelprep:auth:reset:' .. oldHash)
                end
                redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2])
                redis.call('SET', KEYS[2], ARGV[3], 'EX', ARGV[2])
                return 1
                """;
        return new DefaultRedisScript<>(script, Long.class);
    }

    /**
     * Atomic single-use token consumption and user pointer cleanup.
     * KEYS[1] = reset:{hash}
     */
    @Bean
    public RedisScript<String> consumeResetTokenScript() {
        String script = """
                local email = redis.call('GET', KEYS[1])
                if email then
                    redis.call('DEL', KEYS[1])
                    redis.call('DEL', 'kestrelprep:auth:reset:user:' .. email)
                end
                return email
                """;
        return new DefaultRedisScript<>(script, String.class);
    }
}
