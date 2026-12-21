package com.billing.shared.dto;

import com.billing.shared.security.SecurityHeaders;

/**
 * Immutable identity and tenant scope extracted from a verified JWT
 * or propagated by the API Gateway via internal HTTP headers.
 */
public record TenantContext(
        String userId,
        String tenantId,
        String role) {

    public boolean isPlatformAdmin() {
        return SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role);
    }

    public boolean isTenantAdmin() {
        return SecurityHeaders.ROLE_TENANT_ADMIN.equals(role);
    }
}
