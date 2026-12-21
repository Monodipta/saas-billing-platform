package com.billing.invoice.entity;

public enum SagaStatus {
    STARTED,
    INVOICE_CREATED,
    PAYMENT_REQUESTED,
    COMPLETED,
    COMPENSATING,
    FAILED_COMPENSATED
}
