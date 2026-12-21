package com.billing.aggregator.service;

import java.time.Duration;
import java.time.YearMonth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.billing.aggregator.dto.UsageEventDto;

/**
 * Hot-path usage aggregation backed by Redis.
 *
 * <ol>
 *   <li>Atomic dedup using {@code SET dedup:usage:{eventId} 1 NX EX 7d}.</li>
 *   <li>Atomic counter increment using {@code INCRBY usage:{tenantId}:{cycle}:{metric} qty}.</li>
 *   <li>Rollback dedup marker if the increment throws so Kafka redelivery can safely retry.</li>
 * </ol>
 */
@Service
public class AggregationService {

    private static final Logger log = LoggerFactory.getLogger(AggregationService.class);

    public static final String DEDUP_PREFIX = "dedup:usage:";
    public static final String USAGE_PREFIX = "usage:";

    private final StringRedisTemplate redisTemplate;
    private final Duration dedupTtl;
    private final Duration counterTtl;

    public AggregationService(
            StringRedisTemplate redisTemplate,
            @Value("${app.usage.dedup-ttl-days:7}") long dedupTtlDays,
            @Value("${app.usage.counter-ttl-days:45}") long counterTtlDays) {
        this.redisTemplate = redisTemplate;
        this.dedupTtl = Duration.ofDays(dedupTtlDays);
        this.counterTtl = Duration.ofDays(counterTtlDays);
    }

    /**
     * @return {@code true} if the event was newly aggregated, {@code false} if it was a duplicate.
     */
    public boolean processEvent(UsageEventDto event) {
        if (event == null || isBlank(event.eventId()) || isBlank(event.tenantId())
                || isBlank(event.metric()) || event.quantity() <= 0) {
            throw new IllegalArgumentException("Invalid usage event payload");
        }

        String dedupKey = DEDUP_PREFIX + event.eventId();
        Boolean isNew = redisTemplate.opsForValue().setIfAbsent(dedupKey, "1", dedupTtl);

        if (!Boolean.TRUE.equals(isNew)) {
            log.debug("Duplicate usage event ignored: eventId={}", event.eventId());
            return false;
        }

        String cycle = isBlank(event.billingCycle()) ? YearMonth.now().toString() : event.billingCycle();
        String usageKey = USAGE_PREFIX + event.tenantId() + ":" + cycle + ":" + event.metric();

        try {
            Long updated = redisTemplate.opsForValue().increment(usageKey, event.quantity());
            redisTemplate.expire(usageKey, counterTtl);
            log.debug("Aggregated {} += {} -> {} (eventId={})", usageKey, event.quantity(), updated, event.eventId());
            return true;
        } catch (RuntimeException ex) {
            // Remove dedup key so Kafka redelivery will retry this event cleanly
            redisTemplate.delete(dedupKey);
            throw ex;
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
