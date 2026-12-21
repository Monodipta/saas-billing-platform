-- Pre-create isolated per-service schemas (ADR-011)
CREATE SCHEMA IF NOT EXISTS auth;
CREATE SCHEMA IF NOT EXISTS billing;
CREATE SCHEMA IF NOT EXISTS usage;
CREATE SCHEMA IF NOT EXISTS invoice;
CREATE SCHEMA IF NOT EXISTS payment;
CREATE SCHEMA IF NOT EXISTS notification;

-- Seed initial tenant metadata safely (idempotent)
CREATE TABLE IF NOT EXISTS billing.tenants (
    id            VARCHAR(100) PRIMARY KEY,
    name          VARCHAR(150) NOT NULL,
    slug          VARCHAR(100) NOT NULL UNIQUE,
    contact_email VARCHAR(255) NOT NULL,
    status        VARCHAR(30)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMP    NOT NULL DEFAULT NOW()
);

INSERT INTO billing.tenants (id, name, slug, contact_email, status)
VALUES
    ('platform', 'LedgerFlow Platform HQ', 'platform-hq', 'admin@ledgerflow.io', 'ACTIVE'),
    ('tenant-acme', 'Acme Cloud Corp', 'acme-cloud', 'billing@acme.io', 'ACTIVE'),
    ('tenant-nova', 'Nova Analytics Inc', 'nova-analytics', 'finance@nova.ai', 'ACTIVE'),
    ('tenant-orion', 'Orion DevTools Ltd', 'orion-devtools', 'ops@orion.dev', 'ACTIVE')
ON CONFLICT (id) DO NOTHING;
