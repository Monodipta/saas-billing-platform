package com.billing.payment.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record ChargeRequest(
            @NotNull UUID invoiceId,
            @NotBlank String tenantId,
            @NotNull UUID subscriptionId,
            @Min(0) long amountCents,
            @NotBlank String idempotencyKey,
            boolean simulateFailure,
            String correlationId) {
    }

    public record PaymentResponse(
            UUID id,
            UUID invoiceId,
            String tenantId,
            UUID subscriptionId,
            long amountCents,
            String currency,
            String status,
            String idempotencyKey,
            String gatewayRef,
            String failureReason,
            int attemptNumber,
            LocalDateTime createdAt) {
    }

    public record WebhookAckResponse(
            String webhookEventId,
            String status,
            boolean duplicate,
            UUID paymentId) {
    }
}
