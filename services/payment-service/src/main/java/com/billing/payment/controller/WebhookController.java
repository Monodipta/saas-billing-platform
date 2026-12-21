package com.billing.payment.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.billing.payment.dto.PaymentDtos.WebhookAckResponse;
import com.billing.payment.service.PaymentService;

import lombok.RequiredArgsConstructor;

/**
 * Public (gateway-bypassed) payment webhook receiver authenticated by HMAC-SHA256 signature.
 */
@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final PaymentService paymentService;

    @PostMapping("/payment")
    public ResponseEntity<WebhookAckResponse> receivePaymentWebhook(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature) {
        return ResponseEntity.ok(paymentService.handleWebhook(rawBody, signature));
    }
}
