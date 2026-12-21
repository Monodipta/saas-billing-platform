package com.billing.aggregator.dto;

import java.time.Instant;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record UsageEventDto(
        @NotBlank String eventId,
        @NotBlank String tenantId,
        @NotBlank String metric,
        @Min(1) long quantity,
        String billingCycle,
        Instant timestamp) {
}
