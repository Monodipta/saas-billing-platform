package com.billing.auth.dto.request;

public record ResetPasswordRequest(
    String resetSessionToken,
    String newPassword
) {}
