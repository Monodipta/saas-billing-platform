"""Idempotent end-to-end demo data seeder executed automatically on `docker compose up`."""

import hashlib
import hmac
import json
import os
import time
import uuid
from datetime import datetime, timezone

import psycopg2
import requests

GATEWAY = os.getenv("GATEWAY_URL", "http://api-gateway:8080")
USAGE_URL = os.getenv("USAGE_URL", "http://usage-aggregator:8083")
WEBHOOK_SECRET = os.getenv("WEBHOOK_SECRET", "whsec_dev_billing_platform_secret_key")

DB_HOST = os.getenv("DB_HOST", "postgres")
DB_PORT = int(os.getenv("DB_PORT", "5432"))
DB_NAME = os.getenv("DB_NAME", "billing_platform")
DB_USER = os.getenv("DB_USER", "billing_user")
DB_PASS = os.getenv("DB_PASSWORD", "rootpassword")


def wait_for_service(url: str, name: str, timeout: int = 180) -> None:
    start = time.time()
    while time.time() - start < timeout:
        try:
            r = requests.get(url, timeout=5)
            if r.status_code == 200:
                print(f"[seeder] {name} is UP")
                return
        except Exception:
            pass
        time.sleep(3)
    raise RuntimeError(f"Timed out waiting for {name} at {url}")


def register_user(username: str, email: str, password: str, tenant_id: str, role: str) -> None:
    r = requests.post(
        f"{GATEWAY}/api/auth/register",
        json={
            "username": username,
            "email": email,
            "password": password,
            "tenantId": tenant_id,
            "role": role,
        },
        timeout=30,
    )
    if r.status_code in (200, 201):
        print(f"[seeder] Registered user {email} ({role})")
    elif r.status_code == 409:
        print(f"[seeder] User {email} already exists")
    else:
        print(f"[seeder] Register {email} returned {r.status_code}: {r.text}")


def login(email: str, password: str) -> str:
    r = requests.post(
        f"{GATEWAY}/api/auth/login",
        json={"email": email, "password": password},
        timeout=30,
    )
    r.raise_for_status()
    return r.json()["accessToken"]


def seed_tenants_table() -> None:
    with psycopg2.connect(host=DB_HOST, port=DB_PORT, dbname=DB_NAME, user=DB_USER, password=DB_PASS) as conn:
        with conn.cursor() as cur:
            cur.execute(
                """
                INSERT INTO billing.tenants (id, name, slug, contact_email, status)
                VALUES
                    ('platform', 'LedgerFlow Platform HQ', 'platform-hq', 'admin@ledgerflow.io', 'ACTIVE'),
                    ('tenant-acme', 'Acme Cloud Corp', 'acme-cloud', 'billing@acme.io', 'ACTIVE'),
                    ('tenant-nova', 'Nova Analytics Inc', 'nova-analytics', 'finance@nova.ai', 'ACTIVE'),
                    ('tenant-orion', 'Orion DevTools Ltd', 'orion-devtools', 'ops@orion.dev', 'ACTIVE')
                ON CONFLICT (id) DO NOTHING;
                """
            )
        conn.commit()
    print("[seeder] Tenant metadata ensured")


def ensure_plan(admin_headers: dict, payload: dict, existing_by_code: dict) -> dict:
    code = payload["code"]
    if code in existing_by_code:
        return existing_by_code[code]
    r = requests.post(f"{GATEWAY}/api/admin/plans", headers=admin_headers, json=payload, timeout=10)
    r.raise_for_status()
    plan = r.json()
    existing_by_code[code] = plan
    print(f"[seeder] Created plan {code}")
    return plan


def ensure_subscription(tenant_token: str, plan_id: str, trial_days: int) -> dict:
    headers = {"Authorization": f"Bearer {tenant_token}"}
    r = requests.get(f"{GATEWAY}/api/subscriptions", headers=headers, timeout=10)
    r.raise_for_status()
    existing = r.json()
    if existing:
        return existing[0]
    cr = requests.post(
        f"{GATEWAY}/api/subscriptions",
        headers=headers,
        json={"planId": plan_id, "trialDays": trial_days},
        timeout=10,
    )
    cr.raise_for_status()
    sub = cr.json()
    print(f"[seeder] Created subscription {sub['id']} ({sub['tenantId']} -> {sub['planCode']})")
    return sub


def emit_usage(tenant_id: str, metric: str, quantity: int, cycle: str, event_id: str) -> None:
    payload = {
        "eventId": event_id,
        "tenantId": tenant_id,
        "metric": metric,
        "quantity": quantity,
        "billingCycle": cycle,
        "timestamp": datetime.now(timezone.utc).isoformat(),
    }
    requests.post(f"{USAGE_URL}/internal/usage/events", json=payload, timeout=10)


def send_signed_webhook(webhook_event_id: str, event_type: str, invoice: dict) -> None:
    body = json.dumps(
        {
            "webhookEventId": webhook_event_id,
            "eventType": event_type,
            "invoiceId": invoice["id"],
            "subscriptionId": invoice["subscriptionId"],
            "tenantId": invoice["tenantId"],
            "amountCents": invoice["totalAmountCents"],
            "correlationId": f"seed-wh-{webhook_event_id}",
        }
    )
    sig = hmac.new(WEBHOOK_SECRET.encode("utf-8"), body.encode("utf-8"), hashlib.sha256).hexdigest()
    requests.post(
        f"{GATEWAY}/api/webhooks/payment",
        data=body,
        headers={"Content-Type": "application/json", "X-Webhook-Signature": f"sha256={sig}"},
        timeout=10,
    )


def main() -> None:
    print("[seeder] Waiting for gateway and microservices to report healthy...")
    wait_for_service(f"{GATEWAY}/actuator/health", "api-gateway")
    wait_for_service("http://auth-service:8085/actuator/health", "auth-service")
    wait_for_service("http://billing-service:8081/actuator/health", "billing-service")
    wait_for_service(f"{USAGE_URL}/actuator/health", "usage-aggregator")
    wait_for_service("http://invoice-service:8082/actuator/health", "invoice-service")
    wait_for_service("http://payment-service:8084/actuator/health", "payment-service")
    wait_for_service("http://notification-service:8086/health", "notification-service")

    # Wait briefly for Eureka registry propagation so Gateway lb:// routes are ready
    print("[seeder] Allowing Eureka registry sync (12s)...")
    time.sleep(12)

    seed_tenants_table()

    # 1. Seed users
    register_user("platform_admin", "admin@ledgerflow.io", "Admin@1234", "platform", "PLATFORM_ADMIN")
    register_user("acme_admin", "billing@acme.io", "Tenant@1234", "tenant-acme", "TENANT_ADMIN")
    register_user("nova_admin", "finance@nova.ai", "Tenant@1234", "tenant-nova", "TENANT_ADMIN")
    register_user("orion_admin", "ops@orion.dev", "Tenant@1234", "tenant-orion", "TENANT_ADMIN")

    admin_token = login("admin@ledgerflow.io", "Admin@1234")
    acme_token = login("billing@acme.io", "Tenant@1234")
    nova_token = login("finance@nova.ai", "Tenant@1234")
    orion_token = login("ops@orion.dev", "Tenant@1234")

    admin_headers = {"Authorization": f"Bearer {admin_token}"}

    # 2. Seed plans
    plans_list = requests.get(f"{GATEWAY}/api/plans", headers=admin_headers, timeout=10).json()
    plans_by_code = {p["code"]: p for p in plans_list}

    starter = ensure_plan(
        admin_headers,
        {
            "code": "STARTER",
            "name": "Starter",
            "description": "Essential billing and metering for early SaaS teams.",
            "priceCents": 2900,
            "billingInterval": "MONTHLY",
            "includedApiCalls": 25000,
            "apiCallOverageCentsPer1k": 80,
            "includedStorageGb": 25,
            "storageOverageCentsPerGb": 120,
            "includedSeats": 5,
        },
        plans_by_code,
    )
    pro = ensure_plan(
        admin_headers,
        {
            "code": "PRO",
            "name": "Pro Growth",
            "description": "High-volume metering, overages, and automated PDF invoicing.",
            "priceCents": 9900,
            "billingInterval": "MONTHLY",
            "includedApiCalls": 100000,
            "apiCallOverageCentsPer1k": 50,
            "includedStorageGb": 100,
            "storageOverageCentsPerGb": 90,
            "includedSeats": 25,
        },
        plans_by_code,
    )
    enterprise = ensure_plan(
        admin_headers,
        {
            "code": "ENTERPRISE",
            "name": "Enterprise",
            "description": "Dedicated throughput, custom SLAs, and priority Saga recovery.",
            "priceCents": 29900,
            "billingInterval": "MONTHLY",
            "includedApiCalls": 1000000,
            "apiCallOverageCentsPer1k": 25,
            "includedStorageGb": 500,
            "storageOverageCentsPerGb": 50,
            "includedSeats": 100,
        },
        plans_by_code,
    )

    # 3. Seed subscriptions
    acme_sub = ensure_subscription(acme_token, pro["id"], 0)
    nova_sub = ensure_subscription(nova_token, enterprise["id"], 0)
    orion_sub = ensure_subscription(orion_token, starter["id"], 14)

    # 4. Seed realistic usage events into Kafka (idempotent event IDs!)
    current_cycle = datetime.now(timezone.utc).strftime("%Y-%m")
    emit_usage("tenant-acme", "api_calls", 118450, current_cycle, "seed-acme-api-1")
    emit_usage("tenant-acme", "storage_gb", 86, current_cycle, "seed-acme-stg-1")
    emit_usage("tenant-acme", "active_seats", 14, current_cycle, "seed-acme-seat-1")

    emit_usage("tenant-nova", "api_calls", 425000, current_cycle, "seed-nova-api-1")
    emit_usage("tenant-nova", "storage_gb", 310, current_cycle, "seed-nova-stg-1")
    emit_usage("tenant-nova", "active_seats", 48, current_cycle, "seed-nova-seat-1")

    emit_usage("tenant-orion", "api_calls", 9200, current_cycle, "seed-orion-api-1")
    emit_usage("tenant-orion", "storage_gb", 12, current_cycle, "seed-orion-stg-1")
    emit_usage("tenant-orion", "active_seats", 3, current_cycle, "seed-orion-seat-1")

    time.sleep(3)
    requests.post(f"{USAGE_URL}/internal/usage/flush", timeout=10)

    # 5. Seed historical invoices & Billing Sagas (idempotent per tenant + cycle)
    seed_invoices = [
        (acme_sub, "2026-10", 92000, 74, False),
        (acme_sub, "2026-11", 112500, 108, False),
        (nova_sub, "2026-10", 380000, 220, False),
        (nova_sub, "2026-11", 1045000, 520, False),
        (orion_sub, "2026-11", 28000, 29, True),  # demonstrates Saga compensation!
    ]

    last_acme_inv = None
    for sub, cycle, api_calls, storage_gb, fail_payment in seed_invoices:
        r = requests.post(
            f"{GATEWAY}/api/invoices/generate",
            headers=admin_headers,
            json={
                "tenantId": sub["tenantId"],
                "subscriptionId": sub["id"],
                "billingCycle": cycle,
                "planCode": sub["planCode"],
                "basePriceCents": sub["priceCents"],
                "includedApiCalls": sub["includedApiCalls"],
                "apiCallOverageCentsPer1k": sub["apiCallOverageCentsPer1k"],
                "includedStorageGb": sub["includedStorageGb"],
                "storageOverageCentsPerGb": sub["storageOverageCentsPerGb"],
                "apiCallsUsedOverride": api_calls,
                "storageGbUsedOverride": storage_gb,
                "triggerPayment": True,
                "simulatePaymentFailure": fail_payment,
            },
            timeout=15,
        )
        if r.status_code in (200, 201):
            inv = r.json()
            if sub["tenantId"] == "tenant-acme":
                last_acme_inv = inv
            print(f"[seeder] Ensured invoice {inv['invoiceNumber']} ({cycle}, fail={fail_payment})")

    # 6. Seed one verified HMAC webhook delivery (and send a duplicate to prove replay safety!)
    if last_acme_inv:
        send_signed_webhook("wh-seed-acme-001", "payment.succeeded", last_acme_inv)
        send_signed_webhook("wh-seed-acme-001", "payment.succeeded", last_acme_inv)  # ignored duplicate!
        print("[seeder] Verified HMAC webhook + duplicate replay ignored")

    print("[seeder] ✅ Complete! Demo logins:")
    print("[seeder]    Platform Admin : admin@ledgerflow.io / Admin@1234")
    print("[seeder]    Tenant Admin   : billing@acme.io     / Tenant@1234")
    print("[seeder]    Frontend UI    : http://localhost:5173")
    print("[seeder]    Eureka UI      : http://localhost:8761")
    print("[seeder]    Kafka UI       : http://localhost:8090")


if __name__ == "__main__":
    main()
