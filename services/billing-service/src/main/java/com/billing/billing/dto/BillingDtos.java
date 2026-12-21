package com.billing.billing.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.billing.billing.entity.BillingInterval;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class BillingDtos {

    private BillingDtos() {
    }

    public record CreatePlanRequest(
            @NotBlank String code,
            @NotBlank String name,
            String description,
            @NotNull @Min(0) Long priceCents,
            @NotNull BillingInterval billingInterval,
            @NotNull @Min(0) Long includedApiCalls,
            @NotNull @Min(0) Long apiCallOverageCentsPer1k,
            @NotNull @Min(0) Integer includedStorageGb,
            @NotNull @Min(0) Long storageOverageCentsPerGb,
            @NotNull @Min(1) Integer includedSeats) {
    }

    public record UpdatePlanRequest(
            String name,
            String description,
            @NotNull @Min(0) Long priceCents,
            @NotNull BillingInterval billingInterval,
            @NotNull @Min(0) Long includedApiCalls,
            @NotNull @Min(0) Long apiCallOverageCentsPer1k,
            @NotNull @Min(0) Integer includedStorageGb,
            @NotNull @Min(0) Long storageOverageCentsPerGb,
            @NotNull @Min(1) Integer includedSeats) {
    }

    public record PlanResponse(
            UUID id,
            String code,
            String name,
            String description,
            int currentVersion,
            boolean active,
            long priceCents,
            BillingInterval billingInterval,
            long includedApiCalls,
            long apiCallOverageCentsPer1k,
            int includedStorageGb,
            long storageOverageCentsPerGb,
            int includedSeats,
            LocalDateTime effectiveFrom) {
    }

    public record CreateSubscriptionRequest(
            @NotNull UUID planId,
            @Min(0) int trialDays) {
    }

    public record ChangePlanRequest(
            @NotNull UUID newPlanId,
            String reason) {
    }

    public record CancelSubscriptionRequest(
            String reason) {
    }

    public record TransitionSubscriptionRequest(
            @NotBlank String targetStatus,
            String reason) {
    }

    public record SubscriptionResponse(
            UUID id,
            String tenantId,
            UUID planId,
            String planCode,
            String planName,
            int planVersion,
            String status,
            long priceCents,
            BillingInterval billingInterval,
            long includedApiCalls,
            long apiCallOverageCentsPer1k,
            int includedStorageGb,
            long storageOverageCentsPerGb,
            UUID pendingPlanId,
            Integer pendingPlanVersion,
            LocalDateTime currentPeriodStart,
            LocalDateTime currentPeriodEnd,
            LocalDateTime trialEnd,
            LocalDateTime canceledAt,
            int failedPaymentAttempts,
            long prorationChargeCents) {
    }

    public record AuditLogResponse(
            UUID id,
            String tenantId,
            UUID subscriptionId,
            String fromState,
            String toState,
            String action,
            String reason,
            String triggeredBy,
            long prorationCents,
            String correlationId,
            LocalDateTime createdAt) {
    }

    public record UsageMetricResponse(
            String metric,
            long used,
            long quota,
            long overage,
            double utilizationPercent) {
    }

    public record UsageSummaryResponse(
            String tenantId,
            String billingCycle,
            long apiCalls,
            long apiCallsQuota,
            long apiCallsOverage,
            long storageGb,
            long storageQuotaGb,
            long storageOverageGb,
            long activeSeats,
            int seatsQuota) {
    }

    public record TenantResponse(
            String id,
            String name,
            String slug,
            String contactEmail,
            String status,
            LocalDateTime createdAt) {
    }
}
