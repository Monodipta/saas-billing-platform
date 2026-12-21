# Multi-Tenant SaaS Billing & Subscription Platform

A backend-first, event-driven billing engine that handles subscription lifecycle management,
real-time usage metering, idempotent invoice generation, and mock payment processing — modeled
on how internal billing engines work at companies like Stripe Billing and Chargebee.

> **Portfolio project** demonstrating production-style backend engineering:
> correctness under concurrency, idempotency, multi-tenant data isolation, and event-driven consistency.

---

## Documentation

| Document | Description |
|---|---|
| [Architecture](./docs/ARCHITECTURE.md) | System design, service responsibilities, data flows |
| [Data Model](./docs/DATA_MODEL.md) | PostgreSQL schemas, Redis key design, ERDs |
| [ADRs / Decisions](./docs/DECISIONS.md) | Architecture Decision Records (ADR-001 through ADR-039) |
| [Project Guide](./docs/PROJECT_GUIDE.md) | Build order, folder structure, git strategy, local dev setup |
| [PRD](./docs/PRD_SaaS_Billing_Platform.md) | Product requirements, goals, target metrics |
| [Architecture Diagram](./docs/architecture-diagram.png) | Visual service communication map |

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.3.1, Spring Cloud 2023.0.3 |
| Service Discovery & LB | Netflix Eureka, Spring Cloud Gateway, Spring Cloud LoadBalancer |
| Build | Maven (multi-module) |
| Messaging | Apache Kafka (event-driven + Saga pattern) |
| Caching | Redis (JWT blacklist, hot usage totals, deduplication) |
| Database | PostgreSQL 16 (schema-per-service, Flyway migrations) |
| Service-to-service | REST (`lb://`), gRPC / internal contracts, Kafka events |
| Notification service | Python 3.11+ / FastAPI |
| Frontend | React 19, Redux Toolkit, Vite |
| Containers | Docker, Docker Compose (one-command startup + seed data) |

---

## Services

| Service | Port | Responsibility |
|---|---|---|
| Discovery Server (Eureka) | 8761 | Dynamic service registry for all Java microservices |
| API Gateway | 8080 | Reactive JWT + Redis blacklist validation, RBAC, correlation IDs, `lb://` routing |
| Auth Service | 8085 | Login, registration, JWT signing, refresh tokens, sessions, logout blacklist |
| Billing Service | 8081 | Plans, versioning, subscriptions, state machine, audit log, usage reads |
| Usage Aggregator | 8083 | Kafka consumer, Redis dedup + `INCRBY`, periodic PostgreSQL flush |
| Invoice Service | 8082 | Idempotent cycle-close job, PDF generation, Billing Saga orchestrator |
| Payment Service | 8084 | Mock gateway, HMAC-verified idempotent webhook handler, retries |
| Notification Service | 8086 | Kafka billing/payment event consumer, mock email delivery |
| Frontend | 5173 | Admin dashboard (React) |

---

## Quick Start

```bash
# 1. Clone the repo
git clone https://github.com/Monodipta/saas-billing-platform.git
cd saas-billing-platform

# 2. Run unit tests across built modules
mvn test -pl shared,services/discovery-server,services/auth-service,services/api-gateway

# 3. Start full infrastructure (or full stack once Docker Compose module is complete)
docker compose up -d postgres redis kafka zookeeper
```

See [Project Guide](./docs/PROJECT_GUIDE.md) for full setup instructions.

---

## Status

🚧 **In Development** — Build Progress:
- [x] `shared` — JWT claim utils, header constants, `TenantContext`, `ApiErrorResponse`, exceptions
- [x] `auth-service` — hardened auth flows, session persistence, `/me`, Eureka client, Dockerfile, unit tests
- [x] `discovery-server` — Netflix Eureka server (`:8761`), health check, Dockerfile
- [x] `api-gateway` — Spring Cloud Gateway + LoadBalancer (`lb://`), reactive JWT + Redis blacklist, RBAC, CORS, correlation IDs, unit tests
- [x] `billing-service` — immutable plan versioning, subscription state machine, proration, append-only audit log, Kafka Saga participant, Redis usage reads, unit tests
- [x] `usage-aggregator` — manual-commit Kafka consumer, atomic Redis `SET NX` dedup + `INCRBY`, non-blocking `SCAN` flush to PostgreSQL, internal read/flush APIs, unit tests
- [x] `invoice-service` (with Billing Saga) — idempotent invoice generation, OpenPDF export, `@LoadBalanced` service calls, persisted Saga orchestrator, unit tests
- [x] `payment-service` — idempotent charge endpoint, constant-time HMAC-SHA256 webhook verifier, duplicate webhook protection (100× test), Kafka `payment-events` producer
- [x] `notification-service` (Python/FastAPI) — Kafka consumer for `billing-events` & `payment-events`, idempotent PostgreSQL log, REST API, unit tests
- [x] `frontend` (React 19 admin dashboard) — polished SaaS console with Recharts, Redux Toolkit, one-click demo login, plan versioning, Saga trigger & PDF export
- [ ] One-command `docker compose up` with demo seed data
- [ ] Formal GitHub repo polish & load testing suite
