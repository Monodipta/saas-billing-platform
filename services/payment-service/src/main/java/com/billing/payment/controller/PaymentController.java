package com.billing.payment.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.billing.payment.dto.PaymentDtos.ChargeRequest;
import com.billing.payment.dto.PaymentDtos.PaymentResponse;
import com.billing.payment.entity.WebhookEvent;
import com.billing.payment.service.PaymentService;
import com.billing.shared.exception.ForbiddenTenantAccessException;
import com.billing.shared.security.SecurityHeaders;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/internal/payments/charge")
    public ResponseEntity<PaymentResponse> charge(@Valid @RequestBody ChargeRequest request) {
        return ResponseEntity.ok(paymentService.processCharge(request));
    }

    @GetMapping("/api/payments")
    public ResponseEntity<List<PaymentResponse>> list(
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role,
            @RequestParam(defaultValue = "false") boolean all) {
        boolean allForAdmin = all && SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role);
        return ResponseEntity.ok(paymentService.listPayments(tenantId, allForAdmin));
    }

    @GetMapping("/api/payments/{id}")
    public ResponseEntity<PaymentResponse> getById(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        return ResponseEntity.ok(
                paymentService.getPayment(id, tenantId, SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role)));
    }

    @GetMapping("/api/payments/webhooks")
    public ResponseEntity<List<WebhookEvent>> listWebhookAudit(
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        if (!SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role)) {
            throw new ForbiddenTenantAccessException("Platform admin role required");
        }
        return ResponseEntity.ok(paymentService.listWebhookEvents());
    }
}
