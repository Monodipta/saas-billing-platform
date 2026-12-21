package com.billing.auth.service;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.billing.auth.config.JwtProperties;
import com.billing.auth.entity.User;
import com.billing.shared.security.JwtClaimsUtil;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtProperties jwtProperties;

    private Map<String, Object> buildClaims(User user) {
        Map<String, Object> claims = new HashMap<>();
        claims.put(JwtClaimsUtil.CLAIM_USERNAME, user.getUsername());
        claims.put(JwtClaimsUtil.CLAIM_ROLE, user.getRole());
        claims.put(JwtClaimsUtil.CLAIM_TENANT_ID, user.getTenantId());
        claims.put(JwtClaimsUtil.CLAIM_EMAIL, user.getEmail());
        return claims;
    }

    public String generateAccessToken(User user) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .claims(buildClaims(user))
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(new Date(now))
                .expiration(new Date(now + jwtProperties.getAccessTokenExpiryMs()))
                .signWith(JwtClaimsUtil.buildSigningKey(jwtProperties.getSecret()))
                .compact();
    }

    public Claims getClaims(String token) {
        return JwtClaimsUtil.parseClaims(token, jwtProperties.getSecret());
    }

    public String extractSubject(String token) {
        return getClaims(token).getSubject();
    }

    public String extractJti(String token) {
        return JwtClaimsUtil.extractJti(getClaims(token));
    }

    public String extractRole(String token) {
        return getClaims(token).get(JwtClaimsUtil.CLAIM_ROLE, String.class);
    }

    public Date getExpirationDate(String token) {
        return getClaims(token).getExpiration();
    }

    public boolean isTokenValid(String token) {
        return JwtClaimsUtil.isValid(token, jwtProperties.getSecret());
    }
}
