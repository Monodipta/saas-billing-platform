package com.billing.shared.exception;

/** Thrown when a caller attempts to access data or actions outside their tenant/role scope (maps to HTTP 403). */
public class ForbiddenTenantAccessException extends RuntimeException {
    public ForbiddenTenantAccessException(String message) {
        super(message);
    }
}
