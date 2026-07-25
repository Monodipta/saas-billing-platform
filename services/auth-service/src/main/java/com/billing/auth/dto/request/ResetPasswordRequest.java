package com.billing.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank String resetSessionToken,
        @NotBlank(message = "Password cannot be empty") @Size(min = 8, message = "Password must be at least 8 characters") String newPassword) {
}