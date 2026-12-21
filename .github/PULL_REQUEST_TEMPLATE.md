## Summary
<!-- Briefly describe what this PR does and why -->

## Module(s) Affected
- [ ] `shared`
- [ ] `discovery-server`
- [ ] `api-gateway`
- [ ] `auth-service`
- [ ] `billing-service`
- [ ] `usage-aggregator`
- [ ] `invoice-service`
- [ ] `payment-service`
- [ ] `notification-service`
- [ ] `frontend`
- [ ] `docs` / `infra`

## Verification
- [ ] `mvn test` passes
- [ ] Python unit tests pass (if applicable)
- [ ] `npm run build` passes (if applicable)
- [ ] Updated `docs/DECISIONS.md` if an architectural decision changed

## Checklist
- [ ] No secrets or `.env` files committed
- [ ] Multi-tenant isolation preserved (`tenant_id` scoped)
- [ ] Idempotency maintained for billing/payment/usage paths
