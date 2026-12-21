package com.billing.aggregator.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import com.billing.aggregator.dto.UsageEventDto;
import com.billing.aggregator.service.AggregationService;
import com.billing.shared.event.EventTopics;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * Stateless Kafka consumer with manual offset commit.
 * Commits offset ONLY after Redis deduplication and atomic increment succeed,
 * giving effectively-once semantics on crash/redelivery.
 */
@Component
@RequiredArgsConstructor
public class UsageEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UsageEventConsumer.class);

    private final AggregationService aggregationService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = EventTopics.USAGE_EVENTS, groupId = "usage-aggregator-group")
    public void consume(String message, Acknowledgment ack) {
        try {
            UsageEventDto event = objectMapper.readValue(message, UsageEventDto.class);
            aggregationService.processEvent(event);
            ack.acknowledge();
        } catch (IllegalArgumentException ex) {
            log.warn("Dropping malformed usage event: {}", ex.getMessage());
            ack.acknowledge(); // poison-pill event — avoid blocking partition forever
        } catch (Exception ex) {
            // Do NOT acknowledge — Kafka will redeliver after recovery
            log.error("Transient error processing usage event; offset NOT committed: {}", ex.getMessage());
            throw new RuntimeException("Usage aggregation failed; triggering retry", ex);
        }
    }
}
