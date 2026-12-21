package com.billing.invoice.kafka;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.billing.invoice.service.BillingSagaService;
import com.billing.shared.event.EventTopics;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * Completes or compensates Billing Cycle Sagas based on {@code payment-events}.
 */
@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventConsumer.class);

    private final BillingSagaService billingSagaService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "invoice-service-group")
    public void onPaymentEvent(String message) {
        try {
            JsonNode event = objectMapper.readTree(message);
            String eventType = event.path("eventType").asText("");
            String invoiceIdStr = event.path("invoiceId").asText("");
            String correlationId = event.path("correlationId").asText(null);
            String failureReason = event.path("failureReason").asText(null);

            if (invoiceIdStr.isBlank()) {
                return;
            }
            UUID invoiceId = UUID.fromString(invoiceIdStr);

            if ("payment.succeeded".equals(eventType)) {
                log.info("Completing saga for invoice={} (payment.succeeded)", invoiceId);
                billingSagaService.handlePaymentSucceeded(invoiceId, correlationId);
            } else if ("payment.failed".equals(eventType)) {
                log.info("Compensating saga for invoice={} (payment.failed)", invoiceId);
                billingSagaService.handlePaymentFailed(invoiceId, failureReason, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed processing payment event in invoice-service: {}", ex.getMessage());
        }
    }
}
