package com.billing.billing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;

/**
 * Computes integer-cent proration for immediate mid-cycle plan upgrades.
 */
@Service
public class ProrationService {

    public long calculateUpgradeChargeCents(
            long oldPriceCents,
            long newPriceCents,
            LocalDateTime periodStart,
            LocalDateTime periodEnd,
            LocalDateTime now) {

        long totalSeconds = Math.max(1L, Duration.between(periodStart, periodEnd).getSeconds());
        long remainingSeconds = Duration.between(now, periodEnd).getSeconds();
        if (remainingSeconds <= 0) {
            remainingSeconds = 0;
        } else if (remainingSeconds > totalSeconds) {
            remainingSeconds = totalSeconds;
        }

        BigDecimal ratio = BigDecimal.valueOf(remainingSeconds)
                .divide(BigDecimal.valueOf(totalSeconds), 8, RoundingMode.HALF_UP);

        long unusedCredit = BigDecimal.valueOf(oldPriceCents)
                .multiply(ratio)
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();

        return Math.max(0L, newPriceCents - unusedCredit);
    }
}
