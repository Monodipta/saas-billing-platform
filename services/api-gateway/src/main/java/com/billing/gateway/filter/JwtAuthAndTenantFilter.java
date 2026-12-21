package com.billing.gateway.filter;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.billing.gateway.config.AppGatewayProperties;
import com.billing.shared.dto.ApiErrorResponse;
import com.billing.shared.dto.TenantContext;
import com.billing.shared.security.JwtClaimsUtil;
import com.billing.shared.security.SecurityHeaders;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.jsonwebtoken.Claims;
import reactor.core.publisher.Mono;

/**
 * Global zero-trust security filter for Spring Cloud Gateway.
 *
 * <ol>
 *   <li>Allows explicit public routes (auth endpoints, signed payment webhooks, actuator health).</li>
 *   <li>Validates HS256 JWT signature and expiration using {@link JwtClaimsUtil}.</li>
 *   <li>Checks Redis revocation blacklist ({@code blacklist:jti:<jti>}) reactively.</li>
 *   <li>Enforces coarse RBAC for {@code /api/admin/**} routes ({@code PLATFORM_ADMIN} only).</li>
 *   <li>Strips spoofed identity headers and propagates verified {@code X-Tenant-ID},
 *       {@code X-User-ID}, and {@code X-User-Role} headers downstream.</li>
 * </ol>
 */
@Component
public class JwtAuthAndTenantFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthAndTenantFilter.class);

    private static final List<String> PUBLIC_EXACT_PATHS = List.of(
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/forgot-password",
            "/api/auth/reset-password");

    private static final List<String> PUBLIC_PREFIX_PATHS = List.of(
            "/api/webhooks/",
            "/actuator/");

    private final AppGatewayProperties gatewayProperties;
    private final ReactiveStringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public JwtAuthAndTenantFilter(
            AppGatewayProperties gatewayProperties,
            ReactiveStringRedisTemplate redisTemplate,
            ObjectMapper objectMapper) {
        this.gatewayProperties = gatewayProperties;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        if (HttpMethod.OPTIONS.equals(request.getMethod()) || isPublicPath(path)) {
            return chain.filter(exchange);
        }

        String authHeader = request.getHeaders().getFirst(SecurityHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(SecurityHeaders.BEARER_PREFIX)) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(SecurityHeaders.BEARER_PREFIX.length());
        Claims claims;
        try {
            claims = JwtClaimsUtil.parseClaims(token, gatewayProperties.getJwtSecret());
        } catch (RuntimeException ex) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired JWT token");
        }

        String jti = JwtClaimsUtil.extractJti(claims);
        String blacklistKey = gatewayProperties.getBlacklistPrefix() + jti;

        Mono<Boolean> isBlacklistedMono = redisTemplate.hasKey(blacklistKey)
                .defaultIfEmpty(false)
                .onErrorResume(err -> {
                    log.warn("Redis blacklist check failed for jti={}: {}", jti, err.getMessage());
                    return Mono.just(!gatewayProperties.isRedisFailOpen());
                });

        return isBlacklistedMono.flatMap(blacklisted -> {
            if (Boolean.TRUE.equals(blacklisted)) {
                return writeError(exchange, HttpStatus.UNAUTHORIZED, "Token has been revoked");
            }

            TenantContext context = JwtClaimsUtil.extractTenantContext(claims);
            if (context.userId() == null || context.tenantId() == null || context.role() == null) {
                return writeError(exchange, HttpStatus.UNAUTHORIZED, "JWT missing required tenant or role claims");
            }

            if (path.startsWith("/api/admin/") && !context.isPlatformAdmin()) {
                return writeError(exchange, HttpStatus.FORBIDDEN, "Platform admin role required");
            }

            // Strip any client-supplied identity headers before setting verified values
            ServerHttpRequest mutated = request.mutate()
                    .headers(headers -> {
                        headers.remove(SecurityHeaders.TENANT_ID);
                        headers.remove(SecurityHeaders.USER_ID);
                        headers.remove(SecurityHeaders.USER_ROLE);
                        headers.set(SecurityHeaders.TENANT_ID, context.tenantId());
                        headers.set(SecurityHeaders.USER_ID, context.userId());
                        headers.set(SecurityHeaders.USER_ROLE, context.role());
                    })
                    .build();

            return chain.filter(exchange.mutate().request(mutated).build());
        });
    }

    private boolean isPublicPath(String path) {
        if (PUBLIC_EXACT_PATHS.contains(path)) {
            return true;
        }
        return PUBLIC_PREFIX_PATHS.stream().anyMatch(path::startsWith);
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String path = exchange.getRequest().getURI().getPath();
        String correlationId = exchange.getRequest().getHeaders().getFirst(SecurityHeaders.CORRELATION_ID);
        ApiErrorResponse payload = ApiErrorResponse.of(
                status.value(), status.getReasonPhrase(), message, path, correlationId);

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(payload);
        } catch (JsonProcessingException ex) {
            bytes = ("{\"status\":" + status.value() + ",\"message\":\"" + message + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
        }

        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }
}
