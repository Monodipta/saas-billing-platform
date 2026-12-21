package com.billing.shared.security;

/**
 * Shared HTTP header names and role constants used between the API Gateway
 * and all downstream microservices.
 */
public final class SecurityHeaders {

    private SecurityHeaders() {
    }

    public static final String AUTHORIZATION = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";

    /** Propagated by API Gateway after JWT verification. */
    public static final String TENANT_ID = "X-Tenant-ID";
    public static final String USER_ID = "X-User-ID";
    public static final String USER_ROLE = "X-User-Role";

    /** Distributed tracing / structured logging correlation ID. */
    public static final String CORRELATION_ID = "X-Correlation-ID";

    /** System roles encoded in JWT "role" claim. */
    public static final String ROLE_PLATFORM_ADMIN = "PLATFORM_ADMIN";
    public static final String ROLE_TENANT_ADMIN = "TENANT_ADMIN";
}
