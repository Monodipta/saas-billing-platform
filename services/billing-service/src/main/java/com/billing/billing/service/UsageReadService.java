package com.billing.billing.service;

import java.time.YearMonth;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.billing.billing.dto.BillingDtos.UsageSummaryResponse;
import com.billing.billing.entity.PlanVersion;
import com.billing.billing.entity.Subscription;
import com.billing.billing.entity.SubscriptionStatus;
import com.billing.billing.repository.SubscriptionRepository;

import lombok.RequiredArgsConstructor;

/**
 * Serves near-real-time tenant usage totals from Redis hot keys
 * ({@code usage:{tenantId}:{cycle}:{metric}}), paired with the tenant's active plan quotas.
 */
@Service
@RequiredArgsConstructor
public class UsageReadService {

    private static final Logger log = LoggerFactory.getLogger(UsageReadService.class);

    private final StringRedisTemplate redisTemplate;
    private final SubscriptionRepository subscriptionRepository;
    private final PlanService planService;

    public UsageSummaryResponse getCurrentUsage(String tenantId, String billingCycle) {
        String cycle = (billingCycle == null || billingCycle.isBlank())
                ? YearMonth.now().toString()
                : billingCycle;

        long apiCalls = readRedisMetric(tenantId, cycle, "api_calls");
        long storageGb = readRedisMetric(tenantId, cycle, "storage_gb");
        long activeSeats = readRedisMetric(tenantId, cycle, "active_seats");

        long apiCallsQuota = 10_000L;
        long storageQuotaGb = 10L;
        int seatsQuota = 5;

        List<Subscription> subs = subscriptionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        Subscription active = subs.stream()
                .filter(s -> s.getStatus() != SubscriptionStatus.CANCELED)
                .findFirst()
                .orElse(null);

        if (active != null) {
            PlanVersion pv = planService.getPlanVersion(active.getPlan().getId(), active.getPlanVersion());
            apiCallsQuota = pv.getIncludedApiCalls();
            storageQuotaGb = pv.getIncludedStorageGb();
            seatsQuota = pv.getIncludedSeats();
        }

        return new UsageSummaryResponse(
                tenantId,
                cycle,
                apiCalls,
                apiCallsQuota,
                Math.max(0L, apiCalls - apiCallsQuota),
                storageGb,
                storageQuotaGb,
                Math.max(0L, storageGb - storageQuotaGb),
                activeSeats,
                seatsQuota);
    }

    private long readRedisMetric(String tenantId, String cycle, String metric) {
        String key = "usage:" + tenantId + ":" + cycle + ":" + metric;
        try {
            String value = redisTemplate.opsForValue().get(key);
            return value == null ? 0L : Long.parseLong(value);
        } catch (Exception ex) {
            log.warn("Failed reading Redis usage key {}: {}", key, ex.getMessage());
            return 0L;
        }
    }
}
