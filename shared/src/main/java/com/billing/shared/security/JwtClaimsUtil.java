package com.billing.shared.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import com.billing.shared.dto.TenantContext;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Stateless HS256 JWT parsing utility shared across the platform.
 *
 * <p>Claim names match those issued by {@code auth-service}:
 * {@code sub} (user ID), {@code jti} (token ID), {@code tenantId},
 * {@code role}, {@code userName}, and {@code email}.
 */
public final class JwtClaimsUtil {

    public static final String CLAIM_TENANT_ID = "tenantId";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_USERNAME = "userName";
    public static final String CLAIM_EMAIL = "email";

    private JwtClaimsUtil() {
    }

    public static SecretKey buildSigningKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("JWT secret must not be blank");
        }
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public static Claims parseClaims(String token, String secret) {
        return Jwts.parser()
                .verifyWith(buildSigningKey(secret))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public static boolean isValid(String token, String secret) {
        try {
            parseClaims(token, secret);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public static TenantContext extractTenantContext(Claims claims) {
        return new TenantContext(
                claims.getSubject(),
                claims.get(CLAIM_TENANT_ID, String.class),
                claims.get(CLAIM_ROLE, String.class));
    }

    public static String extractJti(Claims claims) {
        return claims.getId();
    }

    public static String extractUsername(Claims claims) {
        return claims.get(CLAIM_USERNAME, String.class);
    }

    public static String extractEmail(Claims claims) {
        return claims.get(CLAIM_EMAIL, String.class);
    }

    public static long remainingTtlSeconds(Claims claims) {
        Date expiration = claims.getExpiration();
        if (expiration == null) {
            return 0L;
        }
        long remainingMs = expiration.getTime() - System.currentTimeMillis();
        return Math.max(0L, remainingMs / 1000L);
    }
}
