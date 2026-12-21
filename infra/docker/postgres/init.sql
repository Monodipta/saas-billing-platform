-- Pre-create isolated per-service schemas (ADR-011).
-- Tables are created exclusively by each service's Flyway migrations,
-- and demo tenants are inserted by the idempotent seeder container afterward.
CREATE SCHEMA IF NOT EXISTS auth;
CREATE SCHEMA IF NOT EXISTS billing;
CREATE SCHEMA IF NOT EXISTS usage;
CREATE SCHEMA IF NOT EXISTS invoice;
CREATE SCHEMA IF NOT EXISTS payment;
CREATE SCHEMA IF NOT EXISTS notification;
