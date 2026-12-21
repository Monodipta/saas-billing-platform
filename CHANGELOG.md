# Changelog

All notable changes to this project are documented in this file.

## [1.0.0] - 2026-12-21

### Added
- `shared` module with `JwtClaimsUtil`, `SecurityHeaders`, `TenantContext`, `ApiErrorResponse`, `EventTopics`, and domain exceptions.
- `discovery-server` (Netflix Eureka on `:8761`) for dynamic service registration.
- `api-gateway` (Spring Cloud Gateway + LoadBalancer `lb://`) with reactive JWT + Redis blacklist check, RBAC, CORS, and `X-Correlation-ID` propagation.
- `auth-service` hardening with role validation, session persistence, global refresh-token revocation on password reset, `/api/auth/me`, and unit tests.
- `billing-service` with immutable plan versioning, subscription state machine, integer-cent proration, append-only audit log, Redis usage reads, and Kafka Saga participant.
- `usage-aggregator` with manual-commit Kafka consumer, atomic Redis `SET NX` dedup + `INCRBY`, and non-blocking `SCAN` flush to PostgreSQL.
- `invoice-service` with DB-level idempotency, OpenPDF export, `@LoadBalanced` service calls, and orchestrated Billing Cycle Saga state tracking.
- `payment-service` with idempotent charge endpoint, constant-time HMAC-SHA256 webhook verification, and 100× duplicate webhook replay test.
- `notification-service` (Python/FastAPI) consuming `billing-events` and `payment-events` with idempotent PostgreSQL storage.
- `frontend` (React 19 + Redux Toolkit + Tailwind + Recharts) LedgerFlow admin dashboard.
- One-command `docker-compose.yml` launching infrastructure, all services, frontend, and automatic idempotent demo data seeder.
- Formal GitHub repository files (`LICENSE`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, issue/PR templates, GitHub Actions CI).
