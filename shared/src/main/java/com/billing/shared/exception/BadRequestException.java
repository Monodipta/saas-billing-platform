package com.billing.shared.exception;

/** Thrown when a request attempts an invalid state transition or fails business validation (maps to HTTP 400). */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
