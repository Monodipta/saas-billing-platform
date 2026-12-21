package com.billing.billing.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.billing.billing.dto.BillingDtos.AuditLogResponse;
import com.billing.billing.dto.BillingDtos.CancelSubscriptionRequest;
import com.billing.billing.dto.BillingDtos.ChangePlanRequest;
import com.billing.billing.dto.BillingDtos.CreateSubscriptionRequest;
import com.billing.billing.dto.BillingDtos.SubscriptionResponse;
import com.billing.billing.service.SubscriptionService;
import com.billing.shared.security.SecurityHeaders;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @PostMapping
    public ResponseEntity<SubscriptionResponse> create(
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @RequestHeader(value = SecurityHeaders.CORRELATION_ID, required = false) String correlationId,
            @Valid @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.createSubscription(tenantId, request, userId, correlationId));
    }

    @GetMapping
    public ResponseEntity<List<SubscriptionResponse>> listMySubscriptions(
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId) {
        return ResponseEntity.ok(subscriptionService.getTenantSubscriptions(tenantId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SubscriptionResponse> getById(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId) {
        return ResponseEntity.ok(subscriptionService.getSubscription(id, tenantId));
    }

    @PatchMapping("/{id}/upgrade")
    public ResponseEntity<SubscriptionResponse> upgrade(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @RequestHeader(value = SecurityHeaders.CORRELATION_ID, required = false) String correlationId,
            @Valid @RequestBody ChangePlanRequest request) {
        return ResponseEntity.ok(
                subscriptionService.upgradeSubscription(id, tenantId, request, userId, correlationId));
    }

    @PatchMapping("/{id}/downgrade")
    public ResponseEntity<SubscriptionResponse> downgrade(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @RequestHeader(value = SecurityHeaders.CORRELATION_ID, required = false) String correlationId,
            @Valid @RequestBody ChangePlanRequest request) {
        return ResponseEntity.ok(
                subscriptionService.downgradeSubscription(id, tenantId, request, userId, correlationId));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<SubscriptionResponse> cancel(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @RequestHeader(value = SecurityHeaders.CORRELATION_ID, required = false) String correlationId,
            @RequestBody(required = false) CancelSubscriptionRequest request) {
        return ResponseEntity.ok(
                subscriptionService.cancelSubscription(id, tenantId, request, userId, correlationId));
    }

    @GetMapping("/{id}/audit-logs")
    public ResponseEntity<List<AuditLogResponse>> auditLogs(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId) {
        return ResponseEntity.ok(subscriptionService.getAuditLogsForSubscription(id, tenantId));
    }
}
