package com.billing.aggregator.controller;

import java.time.Instant;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.billing.aggregator.dto.UsageEventDto;
import com.billing.aggregator.service.FlushService;
import com.billing.shared.event.EventTopics;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/internal/usage")
@RequiredArgsConstructor
public class InternalUsageController {

    private final FlushService flushService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @GetMapping("/{tenantId}/{billingCycle}")
    public ResponseEntity<Map<String, Long>> getUsageTotals(
            @PathVariable String tenantId,
            @PathVariable String billingCycle) {
        return ResponseEntity.ok(flushService.getUsageTotals(tenantId, billingCycle));
    }

    @PostMapping("/flush")
    public ResponseEntity<Map<String, Object>> triggerFlush() {
        int flushed = flushService.flushToPostgres();
        return ResponseEntity.ok(Map.of("flushedKeys", flushed));
    }

    @PostMapping("/events")
    public ResponseEntity<Map<String, String>> publishUsageEvent(@Valid @RequestBody UsageEventDto incoming)
            throws Exception {
        UsageEventDto normalized = new UsageEventDto(
                incoming.eventId() != null && !incoming.eventId().isBlank()
                        ? incoming.eventId()
                        : UUID.randomUUID().toString(),
                incoming.tenantId(),
                incoming.metric(),
                incoming.quantity(),
                incoming.billingCycle() != null && !incoming.billingCycle().isBlank()
                        ? incoming.billingCycle()
                        : YearMonth.now().toString(),
                incoming.timestamp() != null ? incoming.timestamp() : Instant.now());

        String json = objectMapper.writeValueAsString(normalized);
        kafkaTemplate.send(EventTopics.USAGE_EVENTS, normalized.tenantId(), json);
        return ResponseEntity.accepted().body(Map.of("eventId", normalized.eventId(), "status", "queued"));
    }
}
