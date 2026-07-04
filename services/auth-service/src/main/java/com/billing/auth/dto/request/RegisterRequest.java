package com.billing.auth.dto.request;

public record RegisterRequest(
    String username,
    String email,
    String password,
    String tenantId,
    String role
) {}