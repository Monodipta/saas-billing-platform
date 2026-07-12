package com.billing.auth.dto.request;

public record LoginRequest(
        String email,
        String password) {
}
