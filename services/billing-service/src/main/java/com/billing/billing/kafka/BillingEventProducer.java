package com.billing.billing.kafka;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.billing.shared.event.EventTopics;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class BillingEventProducer {

    private static final Logger log = LoggerFactory.getLogger(BillingEventProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final boolean kafkaEnabled;

    public BillingEventProducer(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.billing.kafka-enabled:true}") boolean kafkaEnabled) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.kafkaEnabled = kafkaEnabled;
    }

    public void publish(String eventType, String tenantId, UUID subscriptionId, Map<String, Object> details,
            String correlationId) {
        if (!kafkaEnabled) {
            log.debug("Kafka disabled; skipping event {} for tenant {}", eventType, tenantId);
            return;
        }

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventId", UUID.randomUUID().toString());
            payload.put("eventType", eventType);
            payload.put("tenantId", tenantId);
            payload.put("subscriptionId", subscriptionId != null ? subscriptionId.toString() : null);
            payload.put("correlationId", correlationId);
            payload.put("occurredAt", Instant.now().toString());
            if (details != null) {
                payload.putAll(details);
            }

            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(EventTopics.BILLING_EVENTS, tenantId, json)
                    .whenComplete((res, ex) -> {
                        if (ex != null) {
                            log.warn("Failed to publish {} for tenant {}: {}", eventType, tenantId, ex.getMessage());
                        }
                    });
        } catch (Exception ex) {
            log.warn("Could not serialize/publish {} for tenant {}: {}", eventType, tenantId, ex.getMessage());
        }
    }
}
