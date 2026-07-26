package com.billing.auth.exception;

import java.time.LocalDateTime;

public record ApiExceptionResponse(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path
) {}
