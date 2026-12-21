package com.billing.shared.exception;

/** Thrown when an operation conflicts with existing state or uniqueness constraints (maps to HTTP 409). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
