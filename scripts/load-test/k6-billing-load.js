import http from 'k6/http';
import { check, sleep } from 'k6';

/**
 * Grafana k6 Load Test — SaaS Billing Platform (25,000-User Traffic Model)
 *
 * Capacity model (Little's Law):
 *   25,000 registered/active SaaS users typically have ~1–4% active in the same minute
 *   (250–1,000 concurrent virtual users doing reads/writes every few seconds),
 *   generating ~500–1,500 requests/sec at peak.
 *
 * Usage:
 *   k6 run scripts/load-test/k6-billing-load.js
 *   k6 run -e BASE_URL=http://localhost:8080 -e PEAK_VUS=500 scripts/load-test/k6-billing-load.js
 */

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PEAK_VUS = Number(__ENV.PEAK_VUS || 250);
const EMAIL = __ENV.TEST_EMAIL || 'billing@acme.io';
const PASSWORD = __ENV.TEST_PASSWORD || 'Tenant@1234';

export const options = {
  stages: [
    { duration: '30s', target: Math.round(PEAK_VUS * 0.2) }, // Warm-up (20%)
    { duration: '1m', target: Math.round(PEAK_VUS * 0.6) },  // Ramp up (60%)
    { duration: '2m', target: PEAK_VUS },                    // Peak sustained load (100%)
    { duration: '30s', target: 0 },                          // Cool-down
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],              // < 1% errors
    'http_req_duration{type:read}': ['p(95)<200'],  // PRD SLA: read p95 < 200ms
    'http_req_duration{type:write}': ['p(95)<500'], // PRD SLA: write p95 < 500ms
  },
};

export function setup() {
  const loginRes = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ email: EMAIL, password: PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } }
  );

  check(loginRes, { 'setup login succeeded (200)': (r) => r.status === 200 });
  return { token: loginRes.json('accessToken') };
}

export default function (data) {
  const headers = {
    Authorization: `Bearer ${data.token}`,
    'Content-Type': 'application/json',
  };

  // 1. Read plans (cached/fast read path routed via lb://billing-service)
  const plans = http.get(`${BASE_URL}/api/plans`, { headers, tags: { type: 'read' } });
  check(plans, { 'plans 200': (r) => r.status === 200 });

  // 2. Read tenant subscriptions (tenant-scoped DB query)
  const subs = http.get(`${BASE_URL}/api/subscriptions`, { headers, tags: { type: 'read' } });
  check(subs, { 'subscriptions 200': (r) => r.status === 200 });

  // 3. Read hot usage totals from Redis
  const usage = http.get(`${BASE_URL}/api/usage/current`, { headers, tags: { type: 'read' } });
  check(usage, { 'usage 200': (r) => r.status === 200 });

  // 4. Read invoices (routed via lb://invoice-service)
  const invoices = http.get(`${BASE_URL}/api/invoices`, { headers, tags: { type: 'read' } });
  check(invoices, { 'invoices 200': (r) => r.status === 200 });

  // Simulate user think time (1–2s between dashboard clicks)
  sleep(Math.random() + 1);
}
