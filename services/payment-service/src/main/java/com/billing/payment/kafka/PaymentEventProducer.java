package com.billing.payment.kafka;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.billing.payment.entity.Payment;
import com.billing.shared.event.EventTopics;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class PaymentEventProducer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final boolean kafkaEnabled;

    public PaymentEventProducer(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.payment.kafka-enabled:true}") boolean kafkaEnabled) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.kafkaEnabled = kafkaEnabled;
    }

    public void publishPaymentOutcome(String eventType, Payment payment, String correlationId) {
        if (!kafkaEnabled) {
            return;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventId", UUID.randomUUID().toString());
            payload.put("eventType", eventType);
            payload.put("paymentId", payment.getId().toString());
            payload.put("invoiceId", payment.getInvoiceId().toString());
            payload.put("tenantId", payment.getTenantId());
            payload.put("subscriptionId", payment.getSubscriptionId().toString());
            payload.put("amountCents", payment.getAmountCents());
            payload.put("status", payment.getStatus().name());
            payload.put("failureReason", payment.getFailureReason());
            payload.put("correlationId", correlationId);
            payload.put("occurredAt", Instant.now().toString());

            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(EventTopics.PAYMENT_EVENTS, payment.getTenantId(), json);
        } catch (Exception ex) {
            log.warn("Failed publishing {} for payment={}: {}", eventType, payment.getId(), ex.getMessage());
        }
    }
}
