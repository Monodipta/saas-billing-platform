package com.billing.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Username is required") String username,
        @NotBlank @Email(message = "Valid email is required") String email,
        @NotBlank @Size(min = 8, message = "Password must be at least 8 characters") String password,
        @NotBlank(message = "Tenant ID is required") String tenantId,
        @NotBlank(message = "Role is required") String role) {
}