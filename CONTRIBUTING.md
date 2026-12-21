# Contributing to Multi-Tenant SaaS Billing Platform

Thank you for your interest in contributing! This project follows a clean, module-based workflow.

## Development Workflow

1. Fork the repository and create a feature branch from `main` (e.g., `feat/proration-rules` or `fix/webhook-dedup`).
2. Keep changes scoped to a single service or module whenever possible.
3. Follow **Conventional Commits**:
   - `feat(scope): ...` — new feature
   - `fix(scope): ...` — bug fix
   - `docs: ...` — documentation or ADR updates
   - `test(scope): ...` — unit, integration, or load tests
   - `chore: ...` — build, Docker, or CI updates
4. Record meaningful architectural choices in `docs/DECISIONS.md` as a new ADR.

## Local Checks Before Opening a PR

```bash
# Java multi-module tests
mvn test

# Python notification service tests
python -m unittest discover -s services/notification-service/tests -v

# Frontend TypeScript check & production build
cd frontend && npm ci && npm run build
```

## Pull Request Guidelines

- Explain **what** changed, **why**, and **how** you tested it.
- Do not commit `.env` files, real credentials, or generated build artifacts (`target/`, `dist/`, `node_modules/`).
- Ensure CI checks pass before requesting review.
