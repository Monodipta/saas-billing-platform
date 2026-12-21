CREATE TABLE invoices (
    id                    UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_number        VARCHAR(60)  NOT NULL UNIQUE,
    tenant_id             VARCHAR(100) NOT NULL,
    subscription_id       UUID         NOT NULL,
    billing_cycle         VARCHAR(20)  NOT NULL,
    plan_code             VARCHAR(50)  NOT NULL,
    base_amount_cents     BIGINT       NOT NULL,
    api_overage_cents     BIGINT       NOT NULL DEFAULT 0,
    storage_overage_cents BIGINT       NOT NULL DEFAULT 0,
    total_amount_cents    BIGINT       NOT NULL,
    api_calls_used        BIGINT       NOT NULL DEFAULT 0,
    storage_gb_used       BIGINT       NOT NULL DEFAULT 0,
    status                VARCHAR(30)  NOT NULL,
    due_date              DATE         NOT NULL,
    paid_at               TIMESTAMP,
    created_at            TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_invoice_tenant_cycle UNIQUE (tenant_id, billing_cycle)
);

CREATE TABLE invoice_line_items (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id       UUID         NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    description      VARCHAR(255) NOT NULL,
    quantity         BIGINT       NOT NULL,
    unit_price_cents BIGINT       NOT NULL,
    amount_cents     BIGINT       NOT NULL
);

CREATE TABLE saga_instances (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    saga_type       VARCHAR(50)  NOT NULL,
    tenant_id       VARCHAR(100) NOT NULL,
    subscription_id UUID         NOT NULL,
    invoice_id      UUID,
    billing_cycle   VARCHAR(20)  NOT NULL,
    status          VARCHAR(40)  NOT NULL,
    current_step    VARCHAR(80)  NOT NULL,
    failure_reason  VARCHAR(500),
    correlation_id  VARCHAR(100),
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_invoices_tenant_id    ON invoice.invoices(tenant_id);
CREATE INDEX idx_invoices_status       ON invoice.invoices(status);
CREATE INDEX idx_saga_tenant_id        ON invoice.saga_instances(tenant_id);
CREATE INDEX idx_saga_invoice_id       ON invoice.saga_instances(invoice_id);
