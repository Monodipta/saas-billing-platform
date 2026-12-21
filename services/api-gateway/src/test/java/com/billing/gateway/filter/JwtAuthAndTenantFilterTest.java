package com.billing.gateway.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import com.billing.gateway.config.AppGatewayProperties;
import com.billing.shared.security.JwtClaimsUtil;
import com.billing.shared.security.SecurityHeaders;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import io.jsonwebtoken.Jwts;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class JwtAuthAndTenantFilterTest {

    private static final String SECRET =
            "3cfa76ef14937c1c0ea519f8fc057a80fcd04a7420f8e8bcd0a7567c272e007b";

    private ReactiveStringRedisTemplate redisTemplate;
    private JwtAuthAndTenantFilter filter;

    @BeforeEach
    void setUp() {
        AppGatewayProperties props = new AppGatewayProperties();
        props.setJwtSecret(SECRET);
        props.setBlacklistPrefix("blacklist:jti:");
        props.setRedisFailOpen(false);

        redisTemplate = mock(ReactiveStringRedisTemplate.class);
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        filter = new JwtAuthAndTenantFilter(props, redisTemplate, mapper);
    }

    private String issueToken(String userId, String jti, String tenantId, String role, long ttlMs) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .claims(Map.of(
                        JwtClaimsUtil.CLAIM_TENANT_ID, tenantId,
                        JwtClaimsUtil.CLAIM_ROLE, role,
                        JwtClaimsUtil.CLAIM_USERNAME, "tester",
                        JwtClaimsUtil.CLAIM_EMAIL, "tester@acme.io"))
                .subject(userId)
                .id(jti)
                .issuedAt(new Date(now))
                .expiration(new Date(now + ttlMs))
                .signWith(JwtClaimsUtil.buildSigningKey(SECRET))
                .compact();
    }

    @Test
    void allowsPublicLoginRouteWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login").build());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        verify(chain).filter(exchange);
    }

    @Test
    void allowsWebhookRouteWithoutJwt() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/webhooks/payment").build());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        verify(chain).filter(exchange);
    }

    @Test
    void rejectsMissingAuthorizationHeaderWith401() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/subscriptions").build());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        verify(chain, never()).filter(any());
    }

    @Test
    void rejectsRevokedTokenWith401() {
        String token = issueToken("user-1", "revoked-jti", "tenant-acme", SecurityHeaders.ROLE_TENANT_ADMIN, 60_000);
        when(redisTemplate.hasKey("blacklist:jti:revoked-jti")).thenReturn(Mono.just(true));

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/subscriptions")
                        .header(SecurityHeaders.AUTHORIZATION, "Bearer " + token)
                        .build());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        verify(chain, never()).filter(any());
    }

    @Test
    void rejectsTenantAdminOnAdminRouteWith403() {
        String token = issueToken("user-1", "jti-1", "tenant-acme", SecurityHeaders.ROLE_TENANT_ADMIN, 60_000);
        when(redisTemplate.hasKey("blacklist:jti:jti-1")).thenReturn(Mono.just(false));

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/admin/plans")
                        .header(SecurityHeaders.AUTHORIZATION, "Bearer " + token)
                        .build());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
        verify(chain, never()).filter(any());
    }

    @Test
    void forwardsVerifiedHeadersAndOverwritesSpoofedTenantHeader() {
        String token = issueToken("user-42", "jti-ok", "tenant-acme", SecurityHeaders.ROLE_PLATFORM_ADMIN, 60_000);
        when(redisTemplate.hasKey("blacklist:jti:jti-ok")).thenReturn(Mono.just(false));

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/admin/plans")
                        .header(SecurityHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(SecurityHeaders.TENANT_ID, "spoofed-tenant")
                        .build());

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        ServerWebExchange result = forwarded.get();
        assertEquals("tenant-acme", result.getRequest().getHeaders().getFirst(SecurityHeaders.TENANT_ID));
        assertEquals("user-42", result.getRequest().getHeaders().getFirst(SecurityHeaders.USER_ID));
        assertEquals(SecurityHeaders.ROLE_PLATFORM_ADMIN,
                result.getRequest().getHeaders().getFirst(SecurityHeaders.USER_ROLE));
    }
}
