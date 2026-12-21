package com.billing.gateway.filter;

import java.util.UUID;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.billing.shared.security.SecurityHeaders;

import reactor.core.publisher.Mono;

/**
 * Ensures every request carries an {@code X-Correlation-ID} header both
 * downstream and in the HTTP response for end-to-end log tracing.
 */
@Component
public class CorrelationIdFilter implements GlobalFilter, Ordered {

    @Override
    public int getOrder() {
        return -200;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String existing = exchange.getRequest().getHeaders().getFirst(SecurityHeaders.CORRELATION_ID);
        String correlationId = (existing == null || existing.isBlank())
                ? UUID.randomUUID().toString()
                : existing;

        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .headers(headers -> headers.set(SecurityHeaders.CORRELATION_ID, correlationId))
                .build();

        exchange.getResponse().getHeaders().set(SecurityHeaders.CORRELATION_ID, correlationId);
        return chain.filter(exchange.mutate().request(mutatedRequest).build());
    }
}
