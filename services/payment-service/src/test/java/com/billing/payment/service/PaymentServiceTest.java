package com.billing.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.billing.payment.dto.PaymentDtos.ChargeRequest;
import com.billing.payment.dto.PaymentDtos.PaymentResponse;
import com.billing.payment.dto.PaymentDtos.WebhookAckResponse;
import com.billing.payment.entity.Payment;
import com.billing.payment.entity.PaymentStatus;
import com.billing.payment.entity.WebhookEvent;
import com.billing.payment.kafka.PaymentEventProducer;
import com.billing.payment.repository.PaymentRepository;
import com.billing.payment.repository.WebhookEventRepository;
import com.billing.shared.exception.BadRequestException;
import com.fasterxml.jackson.databind.ObjectMapper;

class PaymentServiceTest {

    private PaymentRepository paymentRepository;
    private WebhookEventRepository webhookEventRepository;
    private WebhookSignatureVerifier verifier;
    private PaymentEventProducer eventProducer;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        webhookEventRepository = mock(WebhookEventRepository.class);
        verifier = new WebhookSignatureVerifier("whsec_unit_test");
        eventProducer = mock(PaymentEventProducer.class);
        service = new PaymentService(
                paymentRepository, webhookEventRepository, verifier, eventProducer, new ObjectMapper());
    }

    @Test
    void processesChargeIdempotently() {
        UUID invId = UUID.randomUUID();
        UUID subId = UUID.randomUUID();
        Payment existing = Payment.builder()
                .id(UUID.randomUUID())
                .invoiceId(invId)
                .tenantId("tenant-acme")
                .subscriptionId(subId)
                .amountCents(9900L)
                .currency("USD")
                .status(PaymentStatus.SUCCEEDED)
                .idempotencyKey("invoice-charge-" + invId)
                .gatewayRef("ch_mock_123")
                .attemptNumber(1)
                .build();

        when(paymentRepository.findByIdempotencyKey("invoice-charge-" + invId))
                .thenReturn(Optional.of(existing));

        PaymentResponse res = service.processCharge(
                new ChargeRequest(invId, "tenant-acme", subId, 9900L, "invoice-charge-" + invId, false, "corr-1"));

        assertEquals(existing.getId(), res.id());
        verify(paymentRepository, times(0)).save(any());
        verify(eventProducer, times(0)).publishPaymentOutcome(any(), any(), any());
    }

    @Test
    void emitsPaymentFailedEventWhenChargeDeclined() {
        UUID invId = UUID.randomUUID();
        UUID subId = UUID.randomUUID();
        when(paymentRepository.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        PaymentResponse res = service.processCharge(
                new ChargeRequest(invId, "tenant-acme", subId, 9900L, "key-fail", true, "corr-fail"));

        assertEquals("FAILED", res.status());
        verify(eventProducer).publishPaymentOutcome(eq("payment.failed"), any(Payment.class), eq("corr-fail"));
    }

    @Test
    void rejectsWebhookWithInvalidHmacSignature() {
        String body = "{\"webhookEventId\":\"evt-bad\"}";
        assertThrows(BadRequestException.class, () -> service.handleWebhook(body, "invalid-signature"));
    }

    @Test
    void hundredDuplicateWebhooksProcessExactlyOnce() {
        UUID invId = UUID.randomUUID();
        UUID subId = UUID.randomUUID();
        String body = String.format(
                "{\"webhookEventId\":\"wh-evt-100\",\"eventType\":\"payment.succeeded\","
                        + "\"invoiceId\":\"%s\",\"subscriptionId\":\"%s\",\"tenantId\":\"tenant-acme\",\"amountCents\":9900}",
                invId, subId);
        String sig = verifier.computeSignature(body);

        Set<String> seen = new HashSet<>();
        when(webhookEventRepository.existsByWebhookEventId(any())).thenAnswer(inv -> seen.contains(inv.getArgument(0)));
        when(webhookEventRepository.save(any(WebhookEvent.class))).thenAnswer(inv -> {
            WebhookEvent ev = inv.getArgument(0);
            ev.setId(UUID.randomUUID());
            seen.add(ev.getWebhookEventId());
            return ev;
        });
        when(paymentRepository.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        int processedCount = 0;
        int duplicateCount = 0;
        for (int i = 0; i < 100; i++) {
            WebhookAckResponse ack = service.handleWebhook(body, sig);
            if (ack.duplicate()) {
                duplicateCount++;
            } else {
                processedCount++;
            }
        }

        assertEquals(1, processedCount);
        assertEquals(99, duplicateCount);
        verify(paymentRepository, times(1)).save(any(Payment.class));
        verify(eventProducer, times(1)).publishPaymentOutcome(eq("payment.succeeded"), any(Payment.class), any());
    }
}
