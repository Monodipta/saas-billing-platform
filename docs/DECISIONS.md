# Architecture Decision Records (ADRs)

> This file captures every significant architectural decision made during the project.
> Each ADR explains: what was decided, why, and what was rejected.
> Update this file every time a meaningful design choice is made.
>
> **Format:** ADR-NNN | Decision | Status | Date

---

## ADR-001 — Monorepo with Maven Multi-Module

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Use a single Git repository (monorepo) with a Maven multi-module build structure.

### Reasoning
- All Java services share a `shared` module containing Avro schemas, protobuf definitions,
  and common utilities (JwtClaimsUtil, shared DTOs). A monorepo makes this dependency trivial.
- Cross-service refactoring happens in a single commit and PR instead of coordinating across repos.
- One `docker-compose.yml` and one CI pipeline covers the entire system.
- Better portfolio presentation: one clean GitHub repo, not five fragmented ones.

### Rejected Alternatives
- **Polyrepo (one repo per service):** Rejected — shared schema changes would require
  coordinating multiple repos and versioning the `shared` library as a published artifact.
- **Nx / Turborepo:** Rejected — these are JavaScript-first tools; Maven is the right choice
  for a Java/Spring Boot backbone.

### Consequences
- All Java service POMs have the root `pom.xml` as their parent.
- Python (notification-service) and React (frontend) manage their own dependencies independently
  inside the monorepo — they are not Maven modules.

---

## ADR-002 — Build Tool: Maven (not Gradle)

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Use Apache Maven as the build tool for all Java services.

### Reasoning
- Maven's XML-based configuration is explicit and well-understood by Java interviewers.
- Spring Boot's official documentation and Spring Initializr use Maven as the default.
- `spring-boot-maven-plugin`, `avro-maven-plugin`, and `protobuf-maven-plugin` have
  mature, well-documented Maven integrations.
- Dependency management via `<dependencyManagement>` in the root POM is straightforward
  and produces predictable builds.

### Rejected Alternatives
- **Gradle (Kotlin DSL):** Better for large-scale monorepos and faster incremental builds,
  but adds complexity for a portfolio project where clarity matters more than build speed.

---

## ADR-003 — API Gateway: Spring Cloud Gateway

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Use Spring Cloud Gateway as the single public entry point for all REST traffic.

### Reasoning
- Native integration with Spring Security for JWT filter chains.
- Reactive (WebFlux-based) — handles high concurrency with fewer threads.
- Route configuration is declarative (YAML or Java DSL) — easy to audit and change.
- Rate limiting via Redis integration is built in (RedisRateLimiter).
- All JWT validation and tenant context propagation happens here — downstream services
  receive enriched requests with `X-Tenant-ID` and `X-User-Role` headers.

### Consequences
- Downstream services NEVER validate JWTs themselves — they trust the headers added by the Gateway.
- The Gateway is the only service with an externally exposed port (8080).
- `/auth/**` routes bypass JWT validation — this is the deliberate exception for login/register.

---

## ADR-004 — JWT Authentication (Stateless, HS256)

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Use stateless JWT authentication signed with HMAC-SHA256 (HS256).
JWTs carry: `sub` (user ID), `tenant_id`, `role`, `iat`, `exp`.

### Reasoning
- Stateless: no session store needed. Services scale horizontally without session affinity.
- JWT carries all identity context the downstream services need — no need to call the
  Auth Service on every request.
- HS256 with a strong shared secret is sufficient for a single-region portfolio project.
  (RSA/ES256 would be better for multi-party systems.)

### Rejected Alternatives
- **Session-based auth (server-side sessions):** Rejected — requires a shared session store
  (Redis), creates statefulness, and complicates horizontal scaling.
- **OAuth2 with external identity provider (Keycloak, Auth0):** Rejected — adds operational
  complexity that is out of scope for v1. Can be added as a future enhancement.
- **RS256 (asymmetric):** Deferred — the added complexity of key pair management is not
  warranted for a single-service signing scenario. Can be upgraded later.

### Consequences
- JWT secret is stored in environment variables — never hardcoded.
- Token expiry is set to 24 hours. No refresh token in v1 (out of scope).
- Compromised tokens cannot be revoked before expiry in v1 (token blacklist not implemented).

---

## ADR-005 — Multi-Tenant Isolation: Query-Level Enforcement

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Enforce tenant data isolation at the database query level by including `tenant_id`
as a mandatory filter in every query, not just at the API routing level.

### Reasoning
- API-level isolation alone (e.g., checking the route) is insufficient — a bug in the
  routing logic could expose cross-tenant data.
- Query-level enforcement means even if the API layer has a bug, the DB query returns
  nothing for the wrong tenant because `WHERE tenant_id = ?` won't match.
- This is the pattern used by Stripe and similar multi-tenant SaaS platforms.

### Implementation
```java
// Every repository method includes tenant_id:
repo.findByIdAndTenantId(subscriptionId, tenantId);
// tenantId always comes from X-Tenant-ID header (set by the Gateway from the JWT)
```

### Rejected Alternatives
- **Row-Level Security (PostgreSQL RLS):** More powerful but adds complexity —
  requires setting the current tenant in the DB session. Deferred to future enhancement.
- **Separate database per tenant:** Not feasible at this scale and scope.

---

## ADR-006 — Usage Metering: Kafka + Redis + PostgreSQL

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Usage events flow through Kafka into the Usage Aggregator, which performs atomic INCRBY
operations in Redis (hot path) and periodically flushes totals to PostgreSQL (durable store).

### Reasoning
- **Kafka:** Decouples event producers from the aggregator. Provides durable storage and
  replay. Partitioned by `tenant_id` for ordered per-tenant processing.
- **Redis INCRBY:** Atomic, O(1) increment. No lock contention even at high concurrency.
  Gives sub-5-second visibility into usage (target metric).
- **PostgreSQL flush:** Provides durability. Redis can be flushed/restarted without data loss.
  PostgreSQL is the authoritative source for invoice computation at cycle close.

### Why not write directly to PostgreSQL?
At 500+ events/sec, writing each event as a DB row creates high write pressure.
Redis absorbs the write burst; PostgreSQL receives periodic aggregate updates.

### Consequences
- Kafka offsets committed only AFTER successful Redis write → at-least-once delivery.
- Event-level deduplication (checking `event_id` in Redis SET) converts at-least-once
  to effectively exactly-once.
- If Redis is unavailable, the aggregator pauses (does not commit offsets) until recovery.

---

## ADR-007 — Invoice Service: gRPC for Internal Data Fetching

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
The Invoice Service fetches usage totals from the Usage Aggregator and plan details from
the Billing Service via gRPC (not REST) at billing cycle close time.

### Reasoning
- gRPC uses HTTP/2 and Protocol Buffers — significantly lower serialization overhead than
  JSON/REST for structured, typed data fetching.
- Protobuf schemas are strongly typed — schema mismatches are caught at compile time,
  not at runtime.
- This is an internal, synchronous, machine-to-machine call — gRPC is the right tool.
- Demonstrates polyglot skill: REST for external-facing APIs, gRPC for internal service calls.

### Rejected Alternatives
- **REST:** Would work, but JSON serialization overhead is unnecessary for an internal call.
- **Direct DB query (Invoice Service queries Usage Aggregator's DB):** Rejected — violates
  service ownership. Each service owns its own data; others must call its API.
- **Kafka event (async):** Invoice generation is synchronous — it needs the data immediately
  to compute the invoice. Async Kafka is not appropriate here.

---

## ADR-008 — Idempotency Strategy

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Three separate idempotency strategies for the three critical operations:

| Operation | Strategy |
|---|---|
| Invoice generation | Check for existing invoice with `(tenant_id, billing_cycle_id)` UNIQUE constraint before computing |
| Webhook processing | Store `webhook_event_id` in `idempotency_keys` table with UNIQUE constraint. Duplicate → 200 OK, skip processing |
| Usage aggregation | Check `event_id` against Redis dedup SET (`SISMEMBER`) before INCRBY |

### Reasoning
- Idempotency is non-negotiable for money-adjacent operations. A double-charge or
  duplicate invoice is a correctness failure, not just a bug.
- Each strategy is tailored to the operation's nature:
  - Invoice: DB-level uniqueness (PostgreSQL enforces it)
  - Webhooks: Explicit key storage (mirrors Stripe's idempotency-key pattern)
  - Usage: Redis-based dedup (fast, appropriate for high-throughput event stream)

### Consequences
- Tests must verify idempotency explicitly: run the same operation N times, assert N=1 result.
- The `stress-test-webhooks.sh` script fires 100 duplicate webhooks and asserts exactly
  1 payment record was created.

---

## ADR-009 — Notification Service: Python / FastAPI

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
The Notification Service is implemented in Python 3.11 with FastAPI, not Java/Spring Boot.

### Reasoning
- Demonstrates polyglot microservices — a key architectural capability that shows up on CVs.
- The notification service is the simplest service (consume Kafka event → log/mock-send).
  Python + kafka-python is a natural fit for lightweight event consumers.
- FastAPI provides an `/actuator`-equivalent health endpoint with minimal boilerplate.

### Consequences
- This service is NOT a Maven module. It manages its own dependencies via `pyproject.toml`.
- In the Docker Compose final setup (Phase 7), it gets its own Dockerfile.

---

## ADR-010 — Infrastructure: Docker Compose for Local Dev

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Use Docker Compose to run all stateful infrastructure locally (PostgreSQL, Redis, Kafka,
Zookeeper, Kafka UI, RedisInsight). Java services run via `mvn spring-boot:run` during
development — NOT in Docker.

### Reasoning
- Docker Compose gives a one-command infrastructure startup without managing local installs.
- Running Java services natively (not in Docker) enables fast iteration: change code →
  recompile → restart in seconds. Dockerizing services adds a build-image step that slows
  the dev loop.
- Services are Dockerized in Phase 7 for the final demo only.

### Port Assignments (no conflicts)

| Service | Host Port |
|---|---|
| PostgreSQL | 5432 |
| Redis | 6379 |
| RedisInsight | 5540 |
| Zookeeper | 2181 |
| Kafka (external) | 9092 |
| Kafka (internal) | 29092 |
| Kafka UI | 8090 |
| API Gateway (local) | 8080 |
| Auth Service (local) | 8085 |
| Billing Service (local) | 8081 |
| Usage Aggregator (local) | 8083 |
| Invoice Service (local) | 8082 |
| Payment Service (local) | 8084 |
| Notification Service (local) | 8086 |
| Frontend (Vite) | 5173 |

### Kafka Dual-Listener Configuration
Kafka runs with two listeners to avoid Docker networking issues:
- `INTERNAL://kafka:29092` — used by containers talking to Kafka (Kafka UI, notification-service in Phase 7)
- `EXTERNAL://localhost:9092` — used by Java services running locally on the host machine

---

## ADR-011 — Database: Single PostgreSQL Instance, Schema-Per-Service

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Run a single PostgreSQL instance locally. Each service owns a dedicated PostgreSQL
**schema** (not a separate database instance) for logical isolation.

### Reasoning
- In production, each service would have its own database instance. But for local dev
  and portfolio purposes, one instance with schema isolation is practical and sufficient.
- Schema-per-service enforces the service boundary: no cross-schema joins are allowed.
  If Service A needs Service B's data, it calls Service B's API.
- Schema isolation makes it easy to migrate to separate instances later.

### Schemas
| Schema | Owner Service |
|---|---|
| `auth` | Auth Service |
| `billing` | Billing Service |
| `usage` | Usage Aggregator |
| `invoice` | Invoice Service |
| `payment` | Payment Service |
| `notification` | Notification Service |

### Consequences
- Each service's `application.yml` will specify its schema in the JDBC URL or via
  `spring.datasource.hikari.schema` property.
- Flyway migrations are scoped per-service — each service manages its own schema migrations.

---

## ADR-012 — JPA Entity Package Naming Convention

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Use `.entity` (e.g., `com.billing.auth.entity`) instead of `.model` for JPA entity classes.

### Reasoning
- Industry standard for Spring Boot applications using JPA is to explicitly label database-mapped classes as entities.
- `.model` is often too generic and is frequently used for domain models or Data Transfer Objects (DTOs) that do not directly map to database tables.
- This creates clear boundaries: `.entity` for database, `.dto` for API payloads.

---

## ADR-013 — Database Migrations (Flyway vs ddl-auto)

**Date:** June 2026  
**Status:** ✅ Accepted

### Decision
Use **Flyway** for all database schema migrations in production and shared environments. Do not rely on Hibernate's `spring.jpa.hibernate.ddl-auto: update`.

### Reasoning
- `ddl-auto: update` is unpredictable and dangerous for production data. It does not handle column renames, deletions, or data transformations safely.
- Flyway enforces version-controlled SQL scripts (e.g., `V1__create_users.sql`). This guarantees that every environment (local, staging, production) has the exact same database state.
- Makes schema changes reviewable in Pull Requests (PRs).

### Consequences
- During initial scaffolding and learning phases, `ddl-auto` may be used locally for rapid prototyping.
- Before a service is considered "feature complete", all its tables must be defined in Flyway migration scripts located in `src/main/resources/db/migration`.

---

## ADR-014 — OTP Storage: Redis (not PostgreSQL)

**Date:** June 2026
**Status:** ✅ Accepted

### Decision
All OTP data (password reset OTPs, email verification OTPs, attempt counters) is stored in Redis — not in PostgreSQL tables.

### Reasoning
- OTPs are inherently temporary. Redis TTL handles expiry automatically — no cleanup job needed.
- Attempt counters use Redis `INCR`, which is atomic — no race conditions.
- PostgreSQL would require a cleanup job, an `expires_at` query on every check, and extra columns.
- Redis is the right tool for short-lived, high-speed, auto-expiring data.

### Rejected Alternatives
- **PostgreSQL `otps` table:** Rejected — overkill for temporary data. Requires manual cleanup and is slower.

---

## ADR-015 — JWT Revocation: Redis Blacklist via JTI

**Date:** June 2026
**Status:** ✅ Accepted

### Decision
On logout, store the JWT's `jti` (JWT ID) in Redis with a TTL equal to the token's remaining lifetime. Every request checks if the `jti` is blacklisted before trusting the token.

### Reasoning
- JWTs are stateless by nature — once issued, they're valid until expiry. Without a revocation mechanism, a stolen or logged-out token can still be used.
- Storing only the `jti` (not the full token) is memory-efficient.
- TTL = remaining lifetime = zero wasted memory after the token would have expired naturally.
- This is the industry-standard pattern for JWT logout in stateless systems.

### Consequences
- The API Gateway must check Redis blacklist on every authenticated request (one `GET` call — sub-millisecond).
- This adds a tiny Redis dependency to the Gateway, but it's necessary for proper security.

---

## ADR-016 — Refresh Token + Session Management

**Date:** June 2026
**Status:** ✅ Accepted

### Decision
Implement long-lived refresh tokens stored in the `refresh_tokens` table (one per device), paired with active session tracking in the `sessions` table.

### Reasoning
- Short-lived access tokens (15-30 min) + long-lived refresh tokens is the industry standard.
- Storing `device_info` and `ip_address` enables per-device logout and suspicious login detection.
- `is_revoked` flag allows targeted revocation (e.g., logout from all devices on password reset).
- Sessions table tracks `last_active_at` for 25k+ user activity monitoring.

### Consequences
- On password reset, all refresh tokens for the user are revoked — forces re-login on all devices.
- Refresh token rotation can be added as a future enhancement (v2).

---

## ADR-017 — Password Reset: Three-Step Flow with Session Token

**Date:** June 2026
**Status:** ✅ Accepted

### Decision
Password reset uses a 3-step flow: (1) Request OTP → (2) Verify OTP → get a short-lived `reset_session_token` → (3) Use token to set new password.

### Reasoning
- Combining OTP verification and password change in one step is less secure. An attacker who intercepts the OTP can immediately change the password.
- The intermediate `password_reset_sessions` token gates the actual password change — it's a one-time-use token valid for 15 minutes only.
- `is_used = true` flag prevents replay attacks.
- This mirrors how Stripe, GitHub, and other production systems handle password resets.

### Consequences
- Three API endpoints are required: `/auth/forgot-password`, `/auth/verify-otp`, `/auth/reset-password`.
- `password_reset_sessions` rows for used/expired tokens can be cleaned up by a scheduled job later.

---

*Add a new ADR every time a significant design decision is made.*
*Even "we decided NOT to do X" decisions are worth recording.*

---

## ADR-018 — DTOs as Java Records, Split into request/response Subpackages

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
All Data Transfer Objects (DTOs) are implemented as Java `record` types, organized into two subpackages:
- `dto/request/` — objects the client sends to the server (e.g., `RegisterRequest`, `LoginRequest`)
- `dto/response/` — objects the server sends back to the client (e.g., `LoginResponse`)

### Reasoning
- Java records are **immutable by design** — no setters means the object cannot be accidentally mutated after creation. DTOs only carry data, so immutability is correct.
- Records auto-generate `constructor`, `equals()`, `hashCode()`, and `toString()` — no Lombok needed.
- JPA `@Entity` classes are **never exposed directly** in API responses — they contain internal fields like `passwordHash` and database annotations that are not part of the API contract.
- Splitting into `request/` and `response/` subpackages makes the intent immediately clear.

### Rejected Alternatives
- **`@Data` Lombok class as DTO:** Rejected — mutable by default; no strong reason to allow mutation of a data-carrying object.
- **Flat `dto/` package:** Rejected — as the service grows, mixing request and response DTOs in one package becomes confusing.

### Consequences
- All API inputs and outputs are decoupled from the database model.
- The service layer is responsible for mapping between entity ↔ DTO.

---

## ADR-019 — Spring Security: Custom SecurityFilterChain, Stateless, No Default User

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
Spring Security is configured with a custom `SecurityFilterChain` that:
1. Disables CSRF protection
2. Sets session policy to `STATELESS`
3. Permits all requests to `/api/auth/**` and blocks everything else
4. Excludes `UserDetailsServiceAutoConfiguration` from Spring Boot autoconfiguration

### Reasoning
- **CSRF disabled:** CSRF attacks exploit browser session cookies. Since auth-service uses JWTs (stateless tokens, not cookies), CSRF is irrelevant.
- **STATELESS session:** JWTs carry all user state. The server never creates an HTTP session. This enables horizontal scaling — any instance can handle any request.
- **`UserDetailsServiceAutoConfiguration` excluded:** Spring Boot's default behavior creates an in-memory user with a random password when no `UserDetailsService` is configured. We exclude it because auth-service manages its own user lookup against PostgreSQL.
- **`/api/auth/**` public:** Register, login, forgot-password, and reset-password endpoints must be reachable without a token.

### Rejected Alternatives
- **Permit all requests globally:** Rejected — protected endpoints (e.g., `/api/auth/me`) would be exposed without authentication.
- **Spring Security default login page:** Rejected — auth-service is a REST API, not a web app with a UI.

### Consequences
- All future endpoints outside `/api/auth/**` automatically require a valid JWT.
- The JWT validation filter (added later) will be inserted into the filter chain before the authorization check.

---

## ADR-020 — Typed Configuration Binding with @ConfigurationProperties

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
All application-specific configuration (JWT secret, token expiry) is bound to strongly-typed Java classes using `@ConfigurationProperties` rather than `@Value` annotations.

Example: `JwtProperties.java` binds the `app.jwt.*` YAML block.

### Reasoning
- `@Value("${app.jwt.secret}")` scattered across multiple classes is hard to refactor and has no type safety.
- `@ConfigurationProperties` groups related config into one class, gives compile-time type safety, and allows IDE autocompletion.
- Lombok `@Data` provides getters/setters that Spring needs to bind values.
- Cannot use Java records here — records are immutable (no setters), and Spring needs setters to inject values.

### Rejected Alternatives
- **`@Value` on each field:** Rejected — no type safety, scattered, difficult to refactor.
- **Java `record` for config class:** Rejected — immutable, no setters, Spring cannot bind values.

### Consequences
- Each logical config group (JWT, Redis, etc.) gets its own `@ConfigurationProperties` class in the `config` package.
- Config is validated at startup — a missing or wrong-type property fails fast instead of failing at runtime.

---

## ADR-021 — Login Identifier: Email (not Username)

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
The login flow accepts `email` + `password`. The `username` field is stored but is not the login identifier.

### Reasoning
- This is a B2B SaaS platform used by businesses, not a social platform.
- Businesses expect to log in with their corporate email address, not a username.
- Email is globally unique and unlikely to be forgotten. Usernames vary per platform.
- Industry standard for B2B SaaS (Stripe, GitHub, Jira, etc.) is email-based login.

### Consequences
- `LoginRequest` DTO has `email` + `password` fields (not `username`).
- `UserRepository.findByEmail()` is the lookup method used at login.
- `username` is still stored in the DB and included in JWT claims for display purposes.

---

## ADR-022 — @Builder.Default for JPA Entity Timestamp Fields

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
Fields with default values in JPA entities that also use Lombok `@Builder` must be annotated with `@Builder.Default`.

```java
@Builder.Default
@Column(name = "created_at", nullable = false)
private LocalDateTime createdAt = LocalDateTime.now();
```

### Reasoning
- Lombok's `@Builder` ignores Java field initializers by design. Without `@Builder.Default`, building an entity with the builder pattern would set these fields to `null`.
- `null` timestamps on `NOT NULL` DB columns cause a constraint violation at insert time.
- `@Builder.Default` preserves the initializer value as the builder's default.

### Consequences
- Any entity with `@Builder` + non-null field initializers must use `@Builder.Default`.
- Applied to `createdAt` and `updatedAt` in `User.java`.
- Must remember to apply to other entities if `@Builder` is added to them.

---

## ADR-023 — REST Controller Layer: AuthController

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
- Base URL: `/api/auth` with versioning handled at gateway level (not in service URL).
- `POST /api/auth/register` → `201 Created`
- `POST /api/auth/login` → `200 OK`
- All endpoints use `@Valid @RequestBody` to trigger DTO validation before reaching the service layer.

### Consequences
- Controller is thin — zero business logic, only delegates to `AuthService`.
- HTTP status codes are semantically correct (`201` for resource creation, `200` for reads/actions).

---

## ADR-024 — Global Exception Handling with @RestControllerAdvice

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
A `GlobalExceptionHandler` class annotated with `@RestControllerAdvice` intercepts all unhandled exceptions from controllers and converts them to structured HTTP responses.

- `RuntimeException` → `409 Conflict` (used for business rule violations like duplicate user)

### Reasoning
- Without a global handler, Spring Security's filter chain intercepts unhandled exceptions and returns `403 Forbidden`, which is misleading.
- Centralizing error handling in one class keeps controllers and services clean.

### Consequences
- All business rule exceptions thrown as `RuntimeException` will return `409 Conflict`.
- Future: should be replaced with custom exception types (e.g., `DuplicateUserException`, `UserNotFoundException`) mapped to their correct HTTP status codes.

---

## ADR-025 — Database Indexes on auth.users Lookup Columns

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
Added Flyway migration `V5__add_indexes.sql` creating indexes on the two most frequently queried columns:
- `idx_users_email ON auth.users(email)`
- `idx_users_username ON auth.users(username)`

### Reasoning
- Login queries filter by `email` on every request. Without an index, PostgreSQL performs a full table scan.
- At 25k+ users, a full table scan on every login is unacceptable.
- Both columns are already declared `UNIQUE` — PostgreSQL creates a unique index for UNIQUE constraints, but we add explicit named indexes for clarity and potential composite index use later.

### Consequences
- Login and duplicate-check queries execute in O(log n) instead of O(n).
- Slight overhead on INSERT — indexes must be updated on every new user. Acceptable since writes are far less frequent than reads.

---

## ADR-026 — Refresh Token Strategy: Hashed Storage, UUID Raw Token

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
On login, the system generates two tokens:
1. **Access token** — JWT, 15 minutes, stateless
2. **Refresh token** — UUID v4, 7 days, stored hashed in PostgreSQL `refresh_tokens` table

The raw refresh token is returned to the client. Only the SHA-256 hash (Base64-encoded) is persisted in the database.

Additional metadata stored per token: `user_id`, `device_info` (User-Agent header), `ip_address` (X-Forwarded-For or remoteAddr), `is_revoked`, `expires_at`, `created_at`.

### Reasoning
- Storing the raw refresh token is equivalent to storing a plaintext password — if the DB is compromised, all refresh tokens become immediately usable.
- SHA-256 hash is one-way: a DB breach exposes only hashes, not usable tokens.
- `device_info` and `ip_address` enable audit trails and anomaly detection (e.g., token used from a different country than where it was issued).

### Consequences
- On token refresh, the incoming raw token is hashed and looked up in the DB — never store or compare raw tokens.
- Logout revokes by setting `is_revoked = true` on the matching token hash.
- `LoginResponse` returns: `accessToken`, `refreshToken` (raw UUID), `tokenType: "Bearer"`, `expiresIn: 900` (seconds).

---

## ADR-027 — Refresh Token Endpoint

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
Implemented `POST /api/auth/refresh` to issue a new access token without requiring the user to re-authenticate with their password.
- Accepts the raw refresh token in the request body.
- Hashes the token and verifies it against the `refresh_tokens` table.
- Ensures the token is not expired, not revoked, and the associated user is active.

### Consequences
- Allows short-lived access tokens (15 mins) for better security while maintaining a seamless user experience (7 days via refresh token).
- If a refresh token is stolen, the attacker can generate access tokens until the refresh token expires or is manually revoked.

---

## ADR-028 — JwtAuthFilter for Stateless Authentication

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
Implemented `JwtAuthFilter` extending `OncePerRequestFilter` to intercept all incoming HTTP requests and validate the JWT.
- Skips validation if the `Authorization` header is missing or doesn't start with `"Bearer "`.
- If valid, extracts the `userId` (subject) and populates the Spring Security `SecurityContextHolder` using a `UsernamePasswordAuthenticationToken`.
- Registered in `SecurityConfig` to run before `UsernamePasswordAuthenticationFilter`.
- `SecurityConfig` configures all endpoints under `/api/auth/**` as `permitAll()` and requires authentication for everything else.

### Consequences
- All non-auth microservice endpoints (and local controllers) are protected by default.
- Microservices can rely on the JWT subject to identify the user making the request.
- Stateless design means no session state is stored in memory, enabling easy horizontal scaling.

---

## ADR-029 — Logout: Redis Blacklist + DB Refresh Token Revocation

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
`POST /api/auth/logout` performs a two-step invalidation:
1. **Access token blacklisting in Redis:** Extracts the `jti` from the access token, calculates remaining TTL, and stores `"blacklist:jti:<jti>"` key in Redis with that TTL. When TTL expires, the key auto-deletes — no cleanup needed.
2. **Refresh token revocation in DB:** Hashes the incoming raw refresh token, finds the record in `refresh_tokens`, sets `is_revoked = true`.

The `JwtAuthFilter` checks Redis on every authenticated request — if the `jti` is found, the request is rejected with `401 Token has been revoked`.

### Reasoning
- JWT is stateless — you can't "delete" it. Blacklisting by `jti` in Redis is the industry-standard approach.
- Redis with TTL is self-cleaning — no scheduled job needed to remove expired blacklist entries.
- Revoking the refresh token in DB prevents the user from generating new access tokens after logout.
- `password: rootpassword` added to Redis config to match Docker Compose `--requirepass` setting.

### Consequences
- Every protected request now has a Redis round-trip to check the blacklist. This is extremely fast (sub-millisecond) for Redis.
- If Redis goes down, the blacklist check fails — tokens will pass through. Future improvement: fail-closed on Redis errors.

---

## ADR-030 — Password Reset via Email with Secure Session Tokens

**Date:** July 2026
**Status:** ✅ Accepted

### Decision
Implemented a secure password reset flow using session tokens sent via email, rather than OTPs.
- `POST /api/auth/forgot-password`: Generates a `UUID` token, hashes it, and stores the hash in the `password_reset_sessions` table with a 15-minute expiry. The raw token is sent to the user's email via **Brevo SMTP** (`spring-boot-starter-mail`). 
- `POST /api/auth/reset-password`: Accepts the raw token and new password. Hashes the token, looks it up in the database, verifies it hasn't expired or been used, hashes the new password with BCrypt, updates the user record, and marks the session as used.

### Reasoning
- **Session Tokens over OTPs**: Tokens sent as a URL (`?token=...`) offer a smoother user experience than typing 6-digit OTPs. 
- **Token Hashing**: Only the SHA-256 hash of the reset token is stored in the DB. If the DB is compromised, attackers cannot use the reset sessions to hijack accounts.
- **Silent Failure on Forgot Password**: If an email does not exist in the system, the API still returns a `200 OK` and does not send an email. This prevents user enumeration attacks where malicious actors probe the API to see which emails are registered.
- **Brevo SMTP**: Used as a reliable, free-tier transactional email relay for development and testing.

### Consequences
- Requires a configured SMTP server to send emails.
- The `is_used` flag prevents token reuse (replay attacks).
- The 15-minute expiry window limits the time an intercepted email could be exploited.

---

## ADR-031 — Service Discovery: Netflix Eureka Server

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
Introduce a dedicated `services/discovery-server` module running Netflix Eureka on port `8761`. All Java microservices register with Eureka so callers resolve logical service names instead of hardcoded hostnames/ports.

### Reasoning
- Decouples services from static host/port addresses — critical when scaling horizontally with multiple instances behind Docker Compose or Kubernetes.
- Gives a single live dashboard (`http://localhost:8761`) to verify health and registration status of every service during demos and interviews.
- `enable-self-preservation: false` in local/Docker dev ensures stopped instances are evicted promptly (within 5s).

### Consequences
- Each Spring Boot service includes `spring-cloud-starter-netflix-eureka-client`.
- Local unit runs default `EUREKA_ENABLED=false` so services/tests can run standalone without requiring the registry; `docker-compose.yml` sets `EUREKA_ENABLED=true`.

---

## ADR-032 — Client-Side Load Balancing via Spring Cloud LoadBalancer

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
Configure Spring Cloud Gateway routes using `lb://<service-name>` URIs backed by **Spring Cloud LoadBalancer** (replacing deprecated Netflix Ribbon).

### Reasoning
- Automatically distributes incoming requests across all healthy instances registered in Eureka for `auth-service`, `billing-service`, `invoice-service`, and `payment-service`.
- Allows scaling any Java service horizontally (e.g., `docker compose up --scale billing-service=3`) with zero Gateway config changes.
- Non-JVM `notification-service` (Python/FastAPI) uses a configurable direct URI (`NOTIFICATION_SERVICE_URI`) since it is primarily a Kafka consumer.

---

## ADR-033 — Reactive Gateway Security: JWT Verification, Redis Blacklist, Header Spoofing Protection & Correlation IDs

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
Implement two ordered WebFlux `GlobalFilter`s in `services/api-gateway`:
1. `CorrelationIdFilter` (order `-200`): propagates or generates `X-Correlation-ID` on both downstream requests and client responses.
2. `JwtAuthAndTenantFilter` (order `-100`):
   - Validates HS256 JWTs using the shared `JwtClaimsUtil`.
   - Checks `blacklist:jti:<jti>` via `ReactiveStringRedisTemplate` (non-blocking on Netty event loop; **fails closed** by default if Redis is unavailable).
   - Enforces coarse RBAC on `/api/admin/**` (`PLATFORM_ADMIN` only).
   - **Strips** any client-supplied `X-Tenant-ID`, `X-User-ID`, and `X-User-Role` headers before setting verified values from the JWT.
   - Bypasses JWT for explicit public auth endpoints, actuator health, and `/api/webhooks/**` (webhooks verify HMAC-SHA256 signatures instead).

### Reasoning
- Blocking Redis calls inside WebFlux would stall Netty event loop threads; reactive Redis keeps latency low under load.
- Stripping incoming identity headers prevents header-spoofing attacks if a client sends a forged `X-Tenant-ID`.
- Fail-closed blacklist behavior guarantees logged-out tokens are never accepted silently during a Redis outage.

---

## ADR-034 — Immutable Plan Versioning & Optimistic Locking on Subscriptions

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
- Updating a plan never overwrites existing pricing/quotas in place. Instead, `PlanService.updatePlan(...)` creates a new immutable `billing.plan_versions` row and increments `plans.current_version`. Existing subscriptions remain pinned to their subscribed `plan_version` until upgrade or renewal.
- `billing.subscriptions` carries a JPA `@Version` column for optimistic locking, preventing lost updates during concurrent upgrade/cancel/payment-retry transitions.
- Every state change writes an append-only row to `billing.audit_logs`.

### Reasoning
- Protects existing customers from unexpected retroactive price changes (FR2).
- Optimistic locking prevents race conditions without holding heavyweight database locks across requests.
- Integer-cent (`Long`) arithmetic with `BigDecimal` `HALF_UP` rounding eliminates floating-point rounding errors in proration math.

---

## ADR-035 — Saga Pattern for Cross-Service Billing Consistency

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
Coordinate cross-service billing transactions across `invoice-service`, `payment-service`, and `billing-service` using the **Saga pattern** instead of distributed 2PC transactions:
- `invoice-service` orchestrates the billing cycle saga (persisting saga state in PostgreSQL `invoice.saga_instances`).
- `payment-service` publishes `payment.succeeded` / `payment.failed` events to Kafka topic `payment-events`.
- `billing-service` listens via `PaymentEventConsumer`:
  - **Forward step (`payment.succeeded`):** transitions `TRIALING` / `PAST_DUE` → `ACTIVE`, resets `failed_payment_attempts`, and applies any scheduled downgrade.
  - **Compensating action (`payment.failed`):** increments `failed_payment_attempts`, moves subscription to `PAST_DUE`, and auto-cancels (`CANCELED`) once `max-failed-payment-attempts` (3) is reached.

### Reasoning
- Each microservice owns its own PostgreSQL schema — ACID transactions cannot span services.
- Sagas with idempotent events and compensating actions guarantee eventual consistency even when downstream steps fail or retry.

---

## ADR-036 — Atomic Redis `SET NX` Dedup & Non-Blocking `SCAN` Flush in Usage Aggregator

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
- Use `SET dedup:usage:{eventId} 1 NX EX 7d` (`setIfAbsent`) instead of separate `SISMEMBER` + `SADD` commands so deduplication is race-free even with multiple aggregator instances sharing a Kafka consumer group.
- Use manual Kafka offset acknowledgment (`ack-mode: manual_immediate`); if Redis `INCRBY` fails, delete the dedup key so redelivery retries cleanly. Malformed poison-pill messages are logged and acked so they never block a partition.
- Flush Redis counters to `usage.usage_totals` using non-blocking Redis `SCAN` (never `KEYS *`) and `ON CONFLICT ... DO UPDATE SET total_quantity = GREATEST(...)` so flushes never regress totals or stall Redis.

### Reasoning
- Separate check-then-set creates a TOCTOU race under concurrent consumers.
- `GREATEST(...)` guarantees monotonic durability even during replays or overlapping flushes.

---

## ADR-037 — Orchestrated Billing Cycle Saga, `@LoadBalanced` RPC & OpenPDF Invoicing

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
- `invoice-service` owns the `invoice.saga_instances` state machine (`STARTED → INVOICE_CREATED → PAYMENT_REQUESTED → COMPLETED / FAILED_COMPENSATED`).
- Enforces **DB-level invoice idempotency** with `UNIQUE (tenant_id, billing_cycle)` on `invoice.invoices` plus a pre-flight lookup returning the existing invoice cleanly on repeat runs.
- Calls `usage-aggregator` and `payment-service` using a `@LoadBalanced RestTemplate` resolved via **Eureka + Spring Cloud LoadBalancer**.
- Uses **OpenPDF** (`com.github.librepdf:openpdf:2.0.2`) to render downloadable A4 PDF invoices at `GET /api/invoices/{id}/pdf`.
- Also fixed a YAML syntax bug in `services/api-gateway/src/main/resources/application.yml` by quoting `"blacklist:jti:"` (trailing colon in an unquoted YAML scalar).

### Reasoning
- Persisting every Saga step makes distributed billing failures auditable and explainable in both the React Admin Dashboard and interviews.
- OpenPDF provides a lightweight, license-friendly PDF engine with zero external binary dependencies.

---

## ADR-038 — Constant-Time HMAC-SHA256 Webhook Verification & Payment Idempotency

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
- Verify incoming webhooks on `/api/webhooks/payment` using **HMAC-SHA256** over the raw request body and **`MessageDigest.isEqual(...)`** (constant-time byte comparison) to prevent timing side-channel attacks.
- Enforce idempotency at two layers:
  - `payment.payments.idempotency_key` (`UNIQUE`) prevents double-charging on repeated charge RPCs.
  - `payment.webhook_events.webhook_event_id` (`UNIQUE`) ignores duplicate webhook deliveries while still returning `200 OK` (`duplicate: true`) so providers stop retrying.
- Publish `payment.succeeded` / `payment.failed` events to Kafka topic `payment-events`, driving Saga completion in `invoice-service` and state transitions/compensation in `billing-service`.

---

## ADR-039 — Polyglot Notification Service (Python / FastAPI) with Idempotent Event Log

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
- Implement `services/notification-service` in Python 3.12 + FastAPI consuming `billing-events` and `payment-events` using `kafka-python-ng` in a resilient background daemon thread with automatic retry on broker restarts.
- Persist notifications into `notification.notification_log` with `event_id UNIQUE` and `INSERT ... ON CONFLICT (event_id) DO NOTHING` so Kafka replays never duplicate notifications.
- Expose tenant-scoped `GET /api/notifications` (and `all=true` for `PLATFORM_ADMIN`) so the Admin Dashboard displays live billing alerts.

---

## ADR-040 — One-Command Docker Compose with Portable Volumes & Idempotent Seeder

**Date:** December 2026  
**Status:** ✅ Accepted

### Decision
- Replace machine-specific host bind mounts (`D:/DockerVolumes/...`) with portable Docker named volumes (`postgres_data`, `redis_data`, `kafka_data`, `zookeeper_data`, `zookeeper_logs`).
- Wire `discovery-server`, `api-gateway`, all 6 backend microservices, `frontend` (Nginx reverse proxy), `kafka-init`, and a one-shot idempotent Python `seeder` into a single `docker-compose.yml` so `docker compose up --build -d` launches the entire populated platform.
- Pre-create all service schemas via `infra/docker/postgres/init.sql` to avoid cold-start schema race conditions.
- Seed data **through real service APIs, Kafka, and HMAC-signed webhooks** (never raw password hashes) so startup doubles as an end-to-end smoke check.
