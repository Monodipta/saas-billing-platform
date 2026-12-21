package com.billing.invoice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.billing.invoice.dto.InvoiceDtos.InvoiceCalculationResult;

class InvoiceCalculationServiceTest {

    private final InvoiceCalculationService service = new InvoiceCalculationService();

    @Test
    void calculatesBaseOnlyWhenWithinQuota() {
        InvoiceCalculationResult result = service.calculate(9900, 100_000, 50, 80_000, 100, 100, 60);
        assertEquals(9900, result.baseAmountCents());
        assertEquals(0, result.apiOverageUnits1k());
        assertEquals(0, result.apiOverageCents());
        assertEquals(0, result.storageOverageGb());
        assertEquals(0, result.storageOverageCents());
        assertEquals(9900, result.totalAmountCents());
    }

    @Test
    void calculatesCeilingApiOverageAndStorageOverage() {
        // 102,450 - 100,000 = 2,450 extra API calls -> ceil(2.45) = 3 units * 50c = 150c
        // 112 - 100 = 12 extra GB * 100c = 1200c
        InvoiceCalculationResult result = service.calculate(9900, 100_000, 50, 102_450, 100, 100, 112);
        assertEquals(3, result.apiOverageUnits1k());
        assertEquals(150, result.apiOverageCents());
        assertEquals(12, result.storageOverageGb());
        assertEquals(1200, result.storageOverageCents());
        assertEquals(11_250, result.totalAmountCents());
    }
}
