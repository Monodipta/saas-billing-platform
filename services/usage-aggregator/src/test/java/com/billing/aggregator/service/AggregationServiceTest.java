package com.billing.aggregator.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.billing.aggregator.dto.UsageEventDto;

class AggregationServiceTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private AggregationService aggregationService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        aggregationService = new AggregationService(redisTemplate, 7, 45);
    }

    @Test
    void aggregatesNewEventInRedis() {
        UsageEventDto event = new UsageEventDto("evt-1", "tenant-acme", "api_calls", 25, "2026-12", Instant.now());
        when(valueOps.setIfAbsent(eq("dedup:usage:evt-1"), eq("1"), any(Duration.class))).thenReturn(true);
        when(valueOps.increment("usage:tenant-acme:2026-12:api_calls", 25L)).thenReturn(125L);

        assertTrue(aggregationService.processEvent(event));
        verify(valueOps).increment("usage:tenant-acme:2026-12:api_calls", 25L);
        verify(redisTemplate).expire(eq("usage:tenant-acme:2026-12:api_calls"), any(Duration.class));
    }

    @Test
    void skipsDuplicateEventWithoutDoubleCounting() {
        UsageEventDto dup = new UsageEventDto("evt-dup", "tenant-acme", "api_calls", 50, "2026-12", Instant.now());
        when(valueOps.setIfAbsent(eq("dedup:usage:evt-dup"), eq("1"), any(Duration.class))).thenReturn(false);

        assertFalse(aggregationService.processEvent(dup));
        verify(valueOps, never()).increment(any(), any(Long.class));
    }

    @Test
    void rollsBackDedupKeyWhenIncrementFails() {
        UsageEventDto event = new UsageEventDto("evt-err", "tenant-acme", "api_calls", 10, "2026-12", Instant.now());
        when(valueOps.setIfAbsent(eq("dedup:usage:evt-err"), eq("1"), any(Duration.class))).thenReturn(true);
        when(valueOps.increment("usage:tenant-acme:2026-12:api_calls", 10L))
                .thenThrow(new IllegalStateException("Redis connection lost"));

        assertThrows(IllegalStateException.class, () -> aggregationService.processEvent(event));
        verify(redisTemplate).delete("dedup:usage:evt-err");
    }

    @Test
    void rejectsInvalidEventPayload() {
        UsageEventDto bad = new UsageEventDto("evt-bad", "", "api_calls", 0, "2026-12", Instant.now());
        assertThrows(IllegalArgumentException.class, () -> aggregationService.processEvent(bad));
    }
}
