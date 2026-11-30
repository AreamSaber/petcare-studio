package com.petcare.common.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Component
public class JwtUtils {

    public static final String TOKEN_TYPE_ACCESS = "ACCESS";
    public static final String TOKEN_TYPE_REFRESH = "REFRESH";
    public static final String CLAIM_TOKEN_VERSION = "tv";

    private final SecretKey secretKey;
    private final long accessExpireSeconds;
    private final long refreshExpireSeconds;

    public JwtUtils(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-expire-seconds:7200}") long accessExpireSeconds,
            @Value("${app.jwt.refresh-expire-seconds:604800}") long refreshExpireSeconds) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpireSeconds = accessExpireSeconds;
        this.refreshExpireSeconds = refreshExpireSeconds;
    }

    public String generateAccessToken(Long userId, String username, String role) {
        return generateAccessToken(userId, username, role, 1);
    }

    public String generateAccessToken(Long userId, String username, String role, Integer tokenVersion) {
        return buildToken(userId, username, role, tokenVersion, TOKEN_TYPE_ACCESS, accessExpireSeconds);
    }

    public String generateRefreshToken(Long userId, String username, String role) {
        return generateRefreshToken(userId, username, role, 1);
    }

    public String generateRefreshToken(Long userId, String username, String role, Integer tokenVersion) {
        return buildToken(userId, username, role, tokenVersion, TOKEN_TYPE_REFRESH, refreshExpireSeconds);
    }

    private String buildToken(Long userId, String username, String role, Integer tokenVersion,
                              String tokenType, long ttlSeconds) {
        int safeTokenVersion = tokenVersion == null ? 1 : tokenVersion;
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", role)
                .claim("tokenType", tokenType)
                .claim(CLAIM_TOKEN_VERSION, safeTokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Integer extractTokenVersion(Claims claims) {
        if (claims == null) {
            return null;
        }
        Object raw = claims.get(CLAIM_TOKEN_VERSION);
        if (raw instanceof Number number) {
            return number.intValue();
        }
        if (raw instanceof String str) {
            try {
                return Integer.parseInt(str.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public long getAccessExpireSeconds() {
        return accessExpireSeconds;
    }
}
