package com.billing.billing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class ProrationServiceTest {

    private final ProrationService prorationService = new ProrationService();

    @Test
    void calculatesHalfCycleUpgradeCharge() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 7, 1, 0, 0); // 30 days
        LocalDateTime mid = LocalDateTime.of(2026, 6, 16, 0, 0); // 15 days left

        // Old plan $40 (4000c) -> 50% unused credit = 2000c; New plan $100 (10000c) -> charge 8000c
        long charge = prorationService.calculateUpgradeChargeCents(4000, 10000, start, end, mid);
        assertEquals(8000, charge);
    }

    @Test
    void chargesFullNewPriceAtEndOfPeriod() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 7, 1, 0, 0);

        long charge = prorationService.calculateUpgradeChargeCents(4000, 10000, start, end, end);
        assertEquals(10000, charge);
    }

    @Test
    void floorsAtZeroWhenUnusedCreditExceedsNewPrice() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 7, 1, 0, 0);

        long charge = prorationService.calculateUpgradeChargeCents(10000, 5000, start, end, start);
        assertEquals(0, charge);
    }
}
