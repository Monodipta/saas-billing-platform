# Security Policy

## Supported Versions

| Version | Supported |
|---|---|
| `1.0.x` (main) | Yes |

## Security Architecture Highlights

- **Stateless JWT + Redis revocation:** Short-lived HS256 access tokens with `jti` blacklisting on logout (fail-closed at the API Gateway).
- **Zero-trust header propagation:** API Gateway strips client-supplied `X-Tenant-ID`, `X-User-ID`, and `X-User-Role` headers before attaching verified JWT claims.
- **Query-level multi-tenant isolation:** Every tenant-owned query scopes explicitly by `tenant_id`.
- **Constant-time HMAC webhook verification:** Payment webhooks verify HMAC-SHA256 signatures via `MessageDigest.isEqual(...)` to prevent timing attacks.
- **Secrets management:** Never commit `.env` files or production secrets; override defaults in `.env` or environment variables.

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities. Report them privately via GitHub **Security Advisories** or directly to the repository maintainer with reproduction steps and impact details.
