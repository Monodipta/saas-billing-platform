package com.billing.shared.dto;

import java.time.LocalDateTime;

/**
 * Standard JSON error payload returned by all backend microservices.
 */
public record ApiErrorResponse(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path,
        String correlationId) {

    public static ApiErrorResponse of(int status, String error, String message, String path) {
        return new ApiErrorResponse(LocalDateTime.now(), status, error, message, path, null);
    }

    public static ApiErrorResponse of(int status, String error, String message, String path, String correlationId) {
        return new ApiErrorResponse(LocalDateTime.now(), status, error, message, path, correlationId);
    }
}
