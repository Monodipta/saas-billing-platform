package com.billing.billing.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.billing.billing.dto.BillingDtos.AuditLogResponse;
import com.billing.billing.dto.BillingDtos.SubscriptionResponse;
import com.billing.billing.dto.BillingDtos.TenantResponse;
import com.billing.billing.dto.BillingDtos.TransitionSubscriptionRequest;
import com.billing.billing.entity.SubscriptionStatus;
import com.billing.billing.repository.TenantRepository;
import com.billing.billing.service.SubscriptionService;
import com.billing.shared.exception.BadRequestException;
import com.billing.shared.exception.ForbiddenTenantAccessException;
import com.billing.shared.security.SecurityHeaders;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final TenantRepository tenantRepository;
    private final SubscriptionService subscriptionService;

    @GetMapping("/tenants")
    public ResponseEntity<List<TenantResponse>> listTenants(
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        requirePlatformAdmin(role);
        List<TenantResponse> tenants = tenantRepository.findAll().stream()
                .map(t -> new TenantResponse(
                        t.getId(), t.getName(), t.getSlug(), t.getContactEmail(), t.getStatus(), t.getCreatedAt()))
                .toList();
        return ResponseEntity.ok(tenants);
    }

    @GetMapping("/subscriptions")
    public ResponseEntity<List<SubscriptionResponse>> listAllSubscriptions(
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        requirePlatformAdmin(role);
        return ResponseEntity.ok(subscriptionService.listAllSubscriptions());
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<AuditLogResponse>> listAllAuditLogs(
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        requirePlatformAdmin(role);
        return ResponseEntity.ok(subscriptionService.getAllAuditLogs());
    }

    @PostMapping("/subscriptions/{id}/transition")
    public ResponseEntity<SubscriptionResponse> transition(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role,
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @RequestHeader(value = SecurityHeaders.CORRELATION_ID, required = false) String correlationId,
            @Valid @RequestBody TransitionSubscriptionRequest request) {
        requirePlatformAdmin(role);
        SubscriptionStatus target;
        try {
            target = SubscriptionStatus.valueOf(request.targetStatus().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid subscription status: " + request.targetStatus());
        }
        return ResponseEntity.ok(
                subscriptionService.transitionStatus(id, target, request.reason(), userId, correlationId));
    }

    private void requirePlatformAdmin(String role) {
        if (!SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role)) {
            throw new ForbiddenTenantAccessException("Platform admin role required");
        }
    }
}
