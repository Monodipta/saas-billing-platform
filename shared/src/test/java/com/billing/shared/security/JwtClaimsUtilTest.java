package com.billing.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.billing.shared.dto.TenantContext;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;

class JwtClaimsUtilTest {

    private static final String TEST_SECRET =
            "3cfa76ef14937c1c0ea519f8fc057a80fcd04a7420f8e8bcd0a7567c272e007b";

    private String issueToken(String userId, String jti, String tenantId, String role, long ttlMs) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .claims(Map.of(
                        JwtClaimsUtil.CLAIM_TENANT_ID, tenantId,
                        JwtClaimsUtil.CLAIM_ROLE, role,
                        JwtClaimsUtil.CLAIM_USERNAME, "alice",
                        JwtClaimsUtil.CLAIM_EMAIL, "alice@acme.io"))
                .subject(userId)
                .id(jti)
                .issuedAt(new Date(now))
                .expiration(new Date(now + ttlMs))
                .signWith(JwtClaimsUtil.buildSigningKey(TEST_SECRET))
                .compact();
    }

    @Test
    void parsesValidTokenAndExtractsTenantContext() {
        String token = issueToken("user-1", "jti-123", "tenant-acme", SecurityHeaders.ROLE_TENANT_ADMIN, 60_000);

        assertTrue(JwtClaimsUtil.isValid(token, TEST_SECRET));

        Claims claims = JwtClaimsUtil.parseClaims(token, TEST_SECRET);
        TenantContext context = JwtClaimsUtil.extractTenantContext(claims);

        assertEquals("user-1", context.userId());
        assertEquals("tenant-acme", context.tenantId());
        assertEquals(SecurityHeaders.ROLE_TENANT_ADMIN, context.role());
        assertTrue(context.isTenantAdmin());
        assertFalse(context.isPlatformAdmin());
        assertEquals("jti-123", JwtClaimsUtil.extractJti(claims));
        assertEquals("alice", JwtClaimsUtil.extractUsername(claims));
        assertEquals("alice@acme.io", JwtClaimsUtil.extractEmail(claims));
        assertTrue(JwtClaimsUtil.remainingTtlSeconds(claims) > 0);
    }

    @Test
    void rejectsExpiredToken() {
        String expired = issueToken("user-1", "jti-exp", "tenant-acme", SecurityHeaders.ROLE_TENANT_ADMIN, -5_000);
        assertFalse(JwtClaimsUtil.isValid(expired, TEST_SECRET));
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        String token = issueToken("user-1", "jti-bad", "tenant-acme", SecurityHeaders.ROLE_PLATFORM_ADMIN, 60_000);
        String otherSecret = "0000000000000000000000000000000000000000000000000000000000000000";
        assertFalse(JwtClaimsUtil.isValid(token, otherSecret));
    }

    @Test
    void identifiesPlatformAdminRole() {
        String token = issueToken("admin-1", "jti-admin", "platform", SecurityHeaders.ROLE_PLATFORM_ADMIN, 60_000);
        Claims claims = JwtClaimsUtil.parseClaims(token, TEST_SECRET);
        TenantContext context = JwtClaimsUtil.extractTenantContext(claims);

        assertTrue(context.isPlatformAdmin());
        assertFalse(context.isTenantAdmin());
    }
}
