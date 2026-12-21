CREATE TABLE usage_totals (
    id             UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id      VARCHAR(100) NOT NULL,
    billing_cycle  VARCHAR(20)  NOT NULL,
    metric         VARCHAR(60)  NOT NULL,
    total_quantity BIGINT       NOT NULL DEFAULT 0,
    updated_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_usage_tenant_cycle_metric UNIQUE (tenant_id, billing_cycle, metric)
);

CREATE INDEX idx_usage_totals_tenant_cycle ON usage.usage_totals(tenant_id, billing_cycle);
