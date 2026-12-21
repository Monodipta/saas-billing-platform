package com.billing.invoice.service;

import org.springframework.stereotype.Service;

import com.billing.invoice.dto.InvoiceDtos.InvoiceCalculationResult;

/**
 * Pure integer-cent invoice charge calculator (base plan + API & storage overages).
 */
@Service
public class InvoiceCalculationService {

    public InvoiceCalculationResult calculate(
            long basePriceCents,
            long includedApiCalls,
            long apiCallOverageCentsPer1k,
            long apiCallsUsed,
            long includedStorageGb,
            long storageOverageCentsPerGb,
            long storageGbUsed) {

        long extraApiCalls = Math.max(0L, apiCallsUsed - includedApiCalls);
        // Ceiling division per started 1,000 API calls
        long apiOverageUnits1k = extraApiCalls == 0 ? 0 : (extraApiCalls + 999L) / 1000L;
        long apiOverageCents = apiOverageUnits1k * apiCallOverageCentsPer1k;

        long storageOverageGb = Math.max(0L, storageGbUsed - includedStorageGb);
        long storageOverageCents = storageOverageGb * storageOverageCentsPerGb;

        long totalCents = basePriceCents + apiOverageCents + storageOverageCents;

        return new InvoiceCalculationResult(
                basePriceCents,
                apiOverageUnits1k,
                apiOverageCents,
                storageOverageGb,
                storageOverageCents,
                totalCents);
    }
}
