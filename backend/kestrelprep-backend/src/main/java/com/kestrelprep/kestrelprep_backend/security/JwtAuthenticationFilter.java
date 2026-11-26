package com.kestrelprep.kestrelprep_backend.security;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String TOKEN_VER_CACHE_PREFIX = "kestrelprep:cache:user:tokenver:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final StringRedisTemplate redisTemplate;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            StringRedisTemplate redisTemplate
    ) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.redisTemplate = redisTemplate;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorizationHeader = request.getHeader("Authorization");

        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorizationHeader.substring(7);

        try {
            if (jwtService.isTokenValid(token) && SecurityContextHolder.getContext().getAuthentication() == null) {
                // Must be an access token, not a refresh token
                String tokenType = jwtService.extractTokenType(token);
                if ("refresh".equalsIgnoreCase(tokenType)) {
                    filterChain.doFilter(request, response);
                    return;
                }

                String email = EmailUtils.normalize(jwtService.extractEmail(token));
                Long tokenVersionFromJwt = jwtService.extractTokenVersion(token);
                String role = jwtService.extractRole(token);
                if (role == null) {
                    role = "USER";
                }

                // Check Redis cache for tokenVersion to avoid hitting MongoDB on every request
                String cacheKey = TOKEN_VER_CACHE_PREFIX + email;
                String cachedVersion = null;
                try {
                    cachedVersion = redisTemplate.opsForValue().get(cacheKey);
                } catch (Exception e) {
                    log.debug("Redis cache read error for tokenVersion: {}", e.getMessage());
                }

                boolean versionValid = false;

                if (cachedVersion != null) {
                    try {
                        versionValid = Long.parseLong(cachedVersion) == tokenVersionFromJwt;
                    } catch (NumberFormatException ignored) {}
                }

                if (!versionValid) {
                    // Cache miss or cached version mismatch: query MongoDB
                    User user = userRepository.findByEmail(email);
                    if (user != null && user.isVerified() && Objects.equals(user.getTokenVersion(), tokenVersionFromJwt)) {
                        versionValid = true;
                    } else {
                        log.debug("JWT rejected: user missing, unverified, or token version mismatch.");
                    }
                }

                if (versionValid) {
                    SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + role);
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(email, null, List.of(authority));
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    // After confirmed MongoDB validation, UPDATE the cache unconditionally
                    // so that a stale cached value cannot block subsequent requests.
                    // (setIfAbsent would leave a stale wrong value in place.)
                    try {
                        redisTemplate.opsForValue().set(
                                cacheKey,
                                String.valueOf(tokenVersionFromJwt),
                                CACHE_TTL
                        );
                    } catch (Exception e) {
                        log.debug("Redis cache refresh failed after MongoDB validation: {}", e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Invalid JWT presented: {}", e.getMessage());
        }

        filterChain.doFilter(request, response);
    }
}