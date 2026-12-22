# LedgerFlow — Multi-Tenant SaaS Billing & Subscription Platform

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.1-6DB33F?logo=springboot)
![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2023.0.3-6DB33F?logo=spring)
![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-7.6.1-231F20?logo=apachekafka)
![Redis](https://img.shields.io/badge/Redis-7-DC382D?logo=redis)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql)
![FastAPI](https://img.shields.io/badge/FastAPI-Python%203.12-009688?logo=fastapi)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react)
![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)

A **backend-first, event-driven multi-tenant billing engine** modeled on internal billing systems at Stripe Billing and Chargebee. It demonstrates production-style distributed systems patterns: **Netflix Eureka service discovery**, **Spring Cloud Gateway + LoadBalancer**, **orchestrated Saga consistency**, **idempotent invoicing & webhooks**, **atomic Redis usage metering**, **multi-tenant isolation**, and a **polished React 19 admin console**.

![LedgerFlow Admin Dashboard](docs/dashboard.png)

---

## Quick Start (Single Command)

Start **PostgreSQL, Redis, Kafka, Zookeeper, Eureka, API Gateway, all 6 microservices, the React Dashboard, AND automatic demo seed data** with one command:

```bash
git clone https://github.com/Monodipta/saas-billing-platform.git
cd saas-billing-platform
docker compose up --build -d
```

Watch the one-shot seeder finish loading demo users, plans, subscriptions, metered usage, invoices, Sagas, and webhooks:

```bash
docker compose logs -f seeder
```

### Access URLs

| Interface | URL | Purpose |
|---|---|---|
| **LedgerFlow Admin Dashboard** | http://localhost:5173 | React 19 console (KPIs, charts, plans, Sagas, PDFs) |
| **API Gateway** | http://localhost:8080 | Single public REST entry point (`lb://` routed) |
| **Eureka Discovery Dashboard** | http://localhost:8761 | Live registered services & instances |
| **Kafka UI** | http://localhost:8090 | Topics, partitions, messages & consumer lag |
| **RedisInsight** | http://localhost:5540 | Hot usage counters, dedup keys & JWT blacklist |

### Demo Login Credentials (Pre-Seeded Automatically)

| Role | Email | Password | Tenant |
|---|---|---|---|
| **Platform Admin** | `admin@ledgerflow.io` | `Admin@1234` | `platform` |
| **Tenant Admin (Acme)** | `billing@acme.io` | `Tenant@1234` | `tenant-acme` |
| **Tenant Admin (Nova)** | `finance@nova.ai` | `Tenant@1234` | `tenant-nova` |
| **Tenant Admin (Orion)** | `ops@orion.dev` | `Tenant@1234` | `tenant-orion` |

*(The login screen also includes **one-click Demo Access** buttons.)*

### Horizontal Scaling / Load Balancing Mode (25,000-User Ready)

Scale stateless microservices horizontally — **Eureka + Spring Cloud LoadBalancer (`lb://`)** automatically spreads traffic across all healthy replicas:

```bash
docker compose -f docker-compose.yml -f docker-compose.scale.yml up --build -d \
  --scale billing-service=3 --scale auth-service=2 --scale usage-aggregator=2 \
  --scale invoice-service=2 --scale payment-service=2
```

### Load Testing & Webhook Stress Test

```bash
# Grafana k6 load test (staged ramp up to 250+ concurrent VUs / 25k-user traffic model)
k6 run -e PEAK_VUS=250 scripts/load-test/k6-billing-load.js

# Zero-dependency Python load tester (works without installing k6)
python scripts/load-test/run_load_test.py --users 100 --requests 1000

# 100x duplicate HMAC-signed webhook idempotency proof (PowerShell)
./scripts/load-test/stress-test-webhooks.ps1 -Count 100
```

To stop everything cleanly:

```bash
docker compose down          # stop containers, keep data
docker compose down -v       # stop containers & reset all volumes
```

---

## Screenshots

| Invoices & PDF Billing | Multi-Tenant Isolation (Acme View) |
|---|---|
| ![Invoices and billing](docs/invoices.png) | ![Tenant isolation view](docs/tenant-isolation.png) |

| Eureka Service Discovery (All Services `UP`) | System Architecture Diagram |
|---|---|
| ![Eureka registry](docs/eureka.png) | ![LedgerFlow architecture](docs/architecture-diagram.png) |

---

## Architecture

```mermaid
flowchart LR
    UI["React 19 Dashboard\n(Nginx :5173)"] -->|/api/**| GW["API Gateway\nSpring Cloud Gateway :8080"]
    GW -.->|Discover| EUR["Eureka Server :8761"]
    GW -->|Check jti blacklist| REDIS[(Redis :6379)]
    GW -->|lb://auth-service| AUTH["Auth Service :8085"]
    GW -->|lb://billing-service| BILL["Billing Service :8081"]
    GW -->|lb://invoice-service| INV["Invoice Service :8082"]
    GW -->|lb://payment-service| PAY["Payment Service :8084"]
    GW -->|HTTP| NOTIF["Notification Service\nPython/FastAPI :8086"]

    INV -->|lb://usage-aggregator| AGG["Usage Aggregator :8083"]
    INV -->|lb://payment-service| PAY

    AGG <--> REDIS
    BILL --> KAFKA[(Apache Kafka :9092)]
    INV --> KAFKA
    PAY --> KAFKA
    KAFKA --> AGG
    KAFKA --> BILL
    KAFKA --> INV
    KAFKA --> NOTIF

    AUTH --> PG[(PostgreSQL 16\nschema-per-service)]
    BILL --> PG
    AGG --> PG
    INV --> PG
    PAY --> PG
    NOTIF --> PG
```

---

## Microservices

| Service | Port | Schema | Key Responsibilities |
|---|---|---|---|
| `discovery-server` | 8761 | — | Netflix Eureka service registry |
| `api-gateway` | 8080 | — | Reactive JWT + Redis blacklist, RBAC, header stripping, correlation IDs, `lb://` routing |
| `auth-service` | 8085 | `auth` | Registration, BCrypt login, HS256 JWT + `jti`, refresh tokens, sessions, reset flow, `/me` |
| `billing-service` | 8081 | `billing` | Immutable plan versioning, subscription state machine, proration, audit trail, Kafka Saga participant |
| `usage-aggregator` | 8083 | `usage` | Manual-commit Kafka consumer, atomic Redis `SET NX` dedup + `INCRBY`, non-blocking `SCAN` flush |
| `invoice-service` | 8082 | `invoice` | Idempotent cycle invoicing (`UNIQUE tenant+cycle`), OpenPDF export, orchestrated Billing Saga |
| `payment-service` | 8084 | `payment` | Idempotent charge endpoint, constant-time HMAC-SHA256 webhooks, `payment-events` producer |
| `notification-service` | 8086 | `notification` | Python 3.12 / FastAPI Kafka consumer, idempotent `event_id` alert log |
| `frontend` | 5173 | — | React 19, Redux Toolkit, Tailwind CSS, Recharts |

---

## Key Engineering Highlights

- **Service Discovery & Load Balancing:** Netflix Eureka + Spring Cloud LoadBalancer (`lb://service-name`) across the Gateway and inter-service `@LoadBalanced RestTemplate` calls.
- **Saga Pattern for Distributed Consistency:** `invoice-service` persists Saga state (`STARTED → INVOICE_CREATED → PAYMENT_REQUESTED → COMPLETED / FAILED_COMPENSATED`). On `payment.failed`, `invoice-service` compensates the invoice and `billing-service` transitions the subscription (`PAST_DUE` → `CANCELED` after 3 failed attempts).
- **Idempotency Everywhere:**
  - Usage metering: `SET dedup:usage:{eventId} 1 NX EX 7d` before `INCRBY` + manual Kafka offset commit.
  - Invoices: `UNIQUE (tenant_id, billing_cycle)` + pre-flight lookup.
  - Payments & webhooks: `UNIQUE idempotency_key` + `UNIQUE webhook_event_id` (verified with a 100× duplicate replay unit test).
- **Multi-Tenant Security:** Gateway strips spoofed `X-Tenant-ID`/`X-User-ID`/`X-User-Role` headers and checks Redis JWT revocation **fail-closed**; downstream services enforce `WHERE tenant_id = ?`.
- **Immutable Plan Versioning:** Updating a plan inserts a new `billing.plan_versions` row so active subscribers stay locked to their original terms until upgrade/renewal.

---

## Running Tests Locally

```bash
# All Java multi-module unit & smoke tests (36+ tests)
mvn test

# Python notification service tests
python -m unittest discover -s services/notification-service/tests -v

# Frontend TypeScript check & production build
cd frontend && npm install && npm run build
```

---

## Documentation

| Document | Description |
|---|---|
| [Architecture](./docs/ARCHITECTURE.md) | System design, service responsibilities, data flows |
| [Data Model](./docs/DATA_MODEL.md) | PostgreSQL schemas, Redis key design, ERDs |
| [ADRs / Decisions](./docs/DECISIONS.md) | Architecture Decision Records (ADR-001 through ADR-040) |
| [Project Guide](./docs/PROJECT_GUIDE.md) | Build order, folder structure, git strategy |
| [PRD](./docs/PRD_SaaS_Billing_Platform.md) | Product requirements, goals, target metrics |
| [Architecture Diagram](./docs/architecture-diagram.png) | Visual service communication map |

---

## Repository Governance

- [Contributing Guide](./CONTRIBUTING.md)
- [Code of Conduct](./CODE_OF_CONDUCT.md)
- [Security Policy](./SECURITY.md)
- [Changelog](./CHANGELOG.md)
- [MIT License](./LICENSE)
