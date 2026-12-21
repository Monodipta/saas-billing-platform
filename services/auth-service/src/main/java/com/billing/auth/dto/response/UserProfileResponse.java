package com.billing.auth.dto.response;

import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String username,
        String email,
        String tenantId,
        String role,
        boolean emailVerified,
        boolean active) {
}
