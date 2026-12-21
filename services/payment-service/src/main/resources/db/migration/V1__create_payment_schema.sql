CREATE TABLE payments (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id      UUID         NOT NULL,
    tenant_id       VARCHAR(100) NOT NULL,
    subscription_id UUID         NOT NULL,
    amount_cents    BIGINT       NOT NULL,
    currency        VARCHAR(10)  NOT NULL DEFAULT 'USD',
    status          VARCHAR(30)  NOT NULL,
    idempotency_key VARCHAR(150) NOT NULL UNIQUE,
    gateway_ref     VARCHAR(100) NOT NULL,
    failure_reason  VARCHAR(500),
    attempt_number  INT          NOT NULL DEFAULT 1,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE webhook_events (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    webhook_event_id VARCHAR(150) NOT NULL UNIQUE,
    event_type       VARCHAR(80)  NOT NULL,
    payload          TEXT         NOT NULL,
    signature_valid  BOOLEAN      NOT NULL,
    processed        BOOLEAN      NOT NULL DEFAULT FALSE,
    received_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_tenant_id  ON payment.payments(tenant_id);
CREATE INDEX idx_payments_invoice_id ON payment.payments(invoice_id);
