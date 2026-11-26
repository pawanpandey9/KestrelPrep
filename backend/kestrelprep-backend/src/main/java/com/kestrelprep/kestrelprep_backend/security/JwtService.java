package com.kestrelprep.kestrelprep_backend.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;

@Service
public class JwtService {

    private static final String ISSUER = "kestrelprep";
    private static final long ACCESS_TOKEN_EXPIRATION_MS = 900_000L; // 15 minutes

    @Value("${jwt.secret:}")
    private String jwtSecret;

    private SecretKey secretKey;

    @PostConstruct
    public void validateAndInitKey() {
        if (jwtSecret == null || jwtSecret.trim().isEmpty()) {
            throw new IllegalStateException(
                    "JWT_SECRET environment variable is missing. It must be provided and be at least 32 bytes (256 bits)."
            );
        }

        byte[] secretBytes = jwtSecret.trim().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 32 bytes (256 bits) long. Current length is "
                            + secretBytes.length + " bytes."
            );
        }

        this.secretKey = Keys.hmacShaKeyFor(secretBytes);
    }

    /**
     * Issues an access token with HS256:
     * sub=userId, email, role, tokenVersion, type=access, iss=kestrelprep, exp=15min.
     */
    public String generateAccessToken(String userId, String email, String role, Long tokenVersion) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(userId)
                .claim("email", email)
                .claim("role", role != null ? role : "USER")
                .claim("tokenVersion", tokenVersion != null ? tokenVersion : 1L)
                .claim("type", "access")
                .issuedAt(new Date(now))
                .expiration(new Date(now + ACCESS_TOKEN_EXPIRATION_MS))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public String generateToken(String email, String role) {
        return generateAccessToken(email, email, role, 1L);
    }

    public Claims extractClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractUserId(String token) {
        return extractClaims(token).getSubject();
    }

    public String extractEmail(String token) {
        Claims claims = extractClaims(token);
        String email = claims.get("email", String.class);
        return (email != null && !email.isBlank()) ? email : claims.getSubject();
    }

    public String extractRole(String token) {
        return extractClaims(token).get("role", String.class);
    }

    public Long extractTokenVersion(String token) {
        Object val = extractClaims(token).get("tokenVersion");
        if (val instanceof Number num) {
            return num.longValue();
        }
        return 1L;
    }

    public String extractTokenType(String token) {
        return extractClaims(token).get("type", String.class);
    }

    public boolean isTokenValid(String token) {
        try {
            Claims claims = extractClaims(token);
            return claims.getExpiration().after(new Date());
        } catch (Exception e) {
            return false;
        }
    }
}