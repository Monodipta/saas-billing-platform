package com.billing.aggregator.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.billing.aggregator.entity.UsageTotal;

public interface UsageTotalRepository extends JpaRepository<UsageTotal, UUID> {

    List<UsageTotal> findByTenantIdAndBillingCycle(String tenantId, String billingCycle);

    @Modifying
    @Transactional
    @Query(value = """
            INSERT INTO usage.usage_totals (id, tenant_id, billing_cycle, metric, total_quantity, updated_at)
            VALUES (gen_random_uuid(), :tenantId, :billingCycle, :metric, :totalQuantity, NOW())
            ON CONFLICT (tenant_id, billing_cycle, metric)
            DO UPDATE SET
                total_quantity = GREATEST(usage.usage_totals.total_quantity, EXCLUDED.total_quantity),
                updated_at = NOW()
            """, nativeQuery = true)
    void upsertTotal(
            @Param("tenantId") String tenantId,
            @Param("billingCycle") String billingCycle,
            @Param("metric") String metric,
            @Param("totalQuantity") long totalQuantity);
}
