CREATE TABLE tenants (
    id            VARCHAR(100) PRIMARY KEY,
    name          VARCHAR(150) NOT NULL,
    slug          VARCHAR(100) NOT NULL UNIQUE,
    contact_email VARCHAR(255) NOT NULL,
    status        VARCHAR(30)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE plans (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(50)  NOT NULL UNIQUE,
    name            VARCHAR(100) NOT NULL,
    description     VARCHAR(500),
    current_version INT          NOT NULL DEFAULT 1,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE plan_versions (
    id                             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id                        UUID        NOT NULL REFERENCES plans(id),
    version                        INT         NOT NULL,
    price_cents                    BIGINT      NOT NULL,
    billing_interval               VARCHAR(20) NOT NULL,
    included_api_calls             BIGINT      NOT NULL,
    api_call_overage_cents_per_1k  BIGINT      NOT NULL DEFAULT 0,
    included_storage_gb            INT         NOT NULL,
    storage_overage_cents_per_gb   BIGINT      NOT NULL DEFAULT 0,
    included_seats                 INT         NOT NULL DEFAULT 5,
    effective_from                 TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_plan_version UNIQUE (plan_id, version)
);

CREATE TABLE subscriptions (
    id                      UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               VARCHAR(100) NOT NULL,
    plan_id                 UUID         NOT NULL REFERENCES plans(id),
    plan_version            INT          NOT NULL,
    status                  VARCHAR(30)  NOT NULL,
    pending_plan_id         UUID         REFERENCES plans(id),
    pending_plan_version    INT,
    current_period_start    TIMESTAMP    NOT NULL,
    current_period_end      TIMESTAMP    NOT NULL,
    trial_end               TIMESTAMP,
    canceled_at             TIMESTAMP,
    failed_payment_attempts INT          NOT NULL DEFAULT 0,
    version                 BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_logs (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       VARCHAR(100) NOT NULL,
    subscription_id UUID         NOT NULL REFERENCES subscriptions(id),
    from_state      VARCHAR(30),
    to_state        VARCHAR(30)  NOT NULL,
    action          VARCHAR(60)  NOT NULL,
    reason          VARCHAR(500),
    triggered_by    VARCHAR(150) NOT NULL,
    proration_cents BIGINT       NOT NULL DEFAULT 0,
    correlation_id  VARCHAR(100),
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscriptions_tenant_id ON billing.subscriptions(tenant_id);
CREATE INDEX idx_subscriptions_status    ON billing.subscriptions(status);
CREATE INDEX idx_audit_logs_tenant_id    ON billing.audit_logs(tenant_id);
CREATE INDEX idx_audit_logs_sub_id       ON billing.audit_logs(subscription_id);
