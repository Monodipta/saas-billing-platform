package com.billing.billing.kafka;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.billing.billing.service.SubscriptionService;
import com.billing.shared.event.EventTopics;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * Saga participant listening to {@code payment-events}.
 * Drives forward transition ({@code ACTIVE}) on payment success and
 * compensating transitions ({@code PAST_DUE} / {@code CANCELED}) on failure.
 */
@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventConsumer.class);

    private final SubscriptionService subscriptionService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "billing-service-group")
    public void onPaymentEvent(String message) {
        try {
            JsonNode event = objectMapper.readTree(message);
            String eventType = event.path("eventType").asText("");
            String subIdStr = event.path("subscriptionId").asText("");
            String correlationId = event.path("correlationId").asText(null);
            String reason = event.path("failureReason").asText(null);

            if (subIdStr.isBlank()) {
                return;
            }
            UUID subscriptionId = UUID.fromString(subIdStr);

            if ("payment.succeeded".equals(eventType)) {
                log.info("Saga payment.succeeded received for subscription={}", subscriptionId);
                subscriptionService.handlePaymentSucceeded(subscriptionId, correlationId);
            } else if ("payment.failed".equals(eventType)) {
                log.info("Saga payment.failed received for subscription={}", subscriptionId);
                subscriptionService.handlePaymentFailed(subscriptionId, reason, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to process payment event payload: {}", ex.getMessage());
        }
    }
}
