package com.billing.aggregator.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.billing.aggregator.entity.UsageTotal;
import com.billing.aggregator.repository.UsageTotalRepository;

import lombok.RequiredArgsConstructor;

/**
 * Periodically flushes hot Redis usage counters into PostgreSQL ({@code usage.usage_totals})
 * using non-blocking {@code SCAN} + idempotent {@code ON CONFLICT ... GREATEST} upsert.
 */
@Service
@RequiredArgsConstructor
public class FlushService {

    private static final Logger log = LoggerFactory.getLogger(FlushService.class);

    private final StringRedisTemplate redisTemplate;
    private final UsageTotalRepository usageTotalRepository;

    @Scheduled(fixedDelayString = "${app.usage.flush-interval-ms:15000}")
    public int flushToPostgres() {
        int flushed = 0;
        ScanOptions options = ScanOptions.scanOptions().match("usage:*:*:*").count(200).build();

        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                String[] parts = key.split(":", 4);
                if (parts.length != 4) {
                    continue;
                }
                String rawValue = redisTemplate.opsForValue().get(key);
                if (rawValue == null) {
                    continue;
                }
                long quantity = Long.parseLong(rawValue);
                usageTotalRepository.upsertTotal(parts[1], parts[2], parts[3], quantity);
                flushed++;
            }
            if (flushed > 0) {
                log.info("Flushed {} usage metric counter(s) from Redis to PostgreSQL", flushed);
            }
        } catch (Exception ex) {
            log.warn("Usage flush encountered an error: {}", ex.getMessage());
        }
        return flushed;
    }

    /**
     * Authoritative read combining PostgreSQL durable totals with live Redis counters
     * (takes max per metric so newly ingested events are visible even before the next flush).
     */
    public Map<String, Long> getUsageTotals(String tenantId, String billingCycle) {
        Map<String, Long> totals = new HashMap<>();

        List<UsageTotal> durable = usageTotalRepository.findByTenantIdAndBillingCycle(tenantId, billingCycle);
        for (UsageTotal row : durable) {
            totals.put(row.getMetric(), row.getTotalQuantity());
        }

        for (String metric : List.of("api_calls", "storage_gb", "active_seats")) {
            String key = "usage:" + tenantId + ":" + billingCycle + ":" + metric;
            try {
                String raw = redisTemplate.opsForValue().get(key);
                if (raw != null) {
                    long live = Long.parseLong(raw);
                    totals.merge(metric, live, Math::max);
                }
            } catch (Exception ex) {
                log.debug("Redis unavailable while reading {}: {}", key, ex.getMessage());
            }
        }

        totals.putIfAbsent("api_calls", 0L);
        totals.putIfAbsent("storage_gb", 0L);
        totals.putIfAbsent("active_seats", 0L);
        return totals;
    }
}
