package com.billing.invoice.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class InvoiceDtos {

    private InvoiceDtos() {
    }

    public record GenerateInvoiceRequest(
            @NotBlank String tenantId,
            @NotNull UUID subscriptionId,
            @NotBlank String billingCycle,
            @NotBlank String planCode,
            @Min(0) long basePriceCents,
            @Min(0) long includedApiCalls,
            @Min(0) long apiCallOverageCentsPer1k,
            @Min(0) long includedStorageGb,
            @Min(0) long storageOverageCentsPerGb,
            Long apiCallsUsedOverride,
            Long storageGbUsedOverride,
            boolean triggerPayment,
            boolean simulatePaymentFailure) {
    }

    public record LineItemDto(
            UUID id,
            String description,
            long quantity,
            long unitPriceCents,
            long amountCents) {
    }

    public record InvoiceResponse(
            UUID id,
            String invoiceNumber,
            String tenantId,
            UUID subscriptionId,
            String billingCycle,
            String planCode,
            long baseAmountCents,
            long apiOverageCents,
            long storageOverageCents,
            long totalAmountCents,
            long apiCallsUsed,
            long storageGbUsed,
            String status,
            LocalDate dueDate,
            LocalDateTime paidAt,
            LocalDateTime createdAt,
            List<LineItemDto> lineItems) {
    }

    public record InvoiceCalculationResult(
            long baseAmountCents,
            long apiOverageUnits1k,
            long apiOverageCents,
            long storageOverageGb,
            long storageOverageCents,
            long totalAmountCents) {
    }

    public record SagaResponse(
            UUID id,
            String sagaType,
            String tenantId,
            UUID subscriptionId,
            UUID invoiceId,
            String billingCycle,
            String status,
            String currentStep,
            String failureReason,
            String correlationId,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
    }
}
