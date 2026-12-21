"""Zero-dependency Python load tester for the SaaS Billing Platform (no k6 install required).

Example:
    python scripts/load-test/run_load_test.py --users 100 --requests 1000
    python scripts/load-test/run_load_test.py --users 250 --requests 5000 --base-url http://localhost:8080
"""

import argparse
import json
import math
import statistics
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed


def http_json(method: str, url: str, headers=None, body=None, timeout: float = 10.0):
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, headers=headers or {}, method=method)
    start = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            resp.read()
            elapsed_ms = (time.perf_counter() - start) * 1000.0
            return resp.status, elapsed_ms
    except urllib.error.HTTPError as e:
        elapsed_ms = (time.perf_counter() - start) * 1000.0
        return e.code, elapsed_ms
    except Exception:
        elapsed_ms = (time.perf_counter() - start) * 1000.0
        return 0, elapsed_ms


def percentile(values, p):
    if not values:
        return 0.0
    sorted_v = sorted(values)
    idx = max(0, min(len(sorted_v) - 1, math.ceil((p / 100.0) * len(sorted_v)) - 1))
    return sorted_v[idx]


def main():
    parser = argparse.ArgumentParser(description="Concurrent load tester for LedgerFlow API Gateway")
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--users", type=int, default=100, help="Concurrent worker threads (virtual users)")
    parser.add_argument("--requests", type=int, default=1000, help="Total requests to execute")
    parser.add_argument("--email", default="billing@acme.io")
    parser.add_argument("--password", default="Tenant@1234")
    args = parser.parse_args()

    # Authenticate once to acquire JWT for authenticated read load
    login_url = f"{args.base_url}/api/auth/login"
    payload = json.dumps({"email": args.email, "password": args.password}).encode("utf-8")
    req = urllib.request.Request(
        login_url, data=payload, headers={"Content-Type": "application/json"}, method="POST"
    )
    with urllib.request.urlopen(req, timeout=10) as resp:
        token = json.loads(resp.read().decode("utf-8"))["accessToken"]

    endpoints = [
        f"{args.base_url}/api/plans",
        f"{args.base_url}/api/subscriptions",
        f"{args.base_url}/api/usage/current",
        f"{args.base_url}/api/invoices",
    ]
    headers = {"Authorization": f"Bearer {token}"}

    print(f"Running load test: {args.requests} requests across {args.users} concurrent VUs -> {args.base_url}")
    latencies = []
    status_counts = {}
    t0 = time.perf_counter()

    with ThreadPoolExecutor(max_workers=args.users) as pool:
        futures = [
            pool.submit(http_json, "GET", endpoints[i % len(endpoints)], headers)
            for i in range(args.requests)
        ]
        for f in as_completed(futures):
            code, ms = f.result()
            latencies.append(ms)
            status_counts[code] = status_counts.get(code, 0) + 1

    total_sec = time.perf_counter() - t0
    rps = args.requests / max(total_sec, 0.001)
    ok = status_counts.get(200, 0)
    err_rate = ((args.requests - ok) / max(args.requests, 1)) * 100.0

    print("\n=== Load Test Report ===")
    print(f"Total requests : {args.requests}")
    print(f"Concurrent VUs : {args.users}")
    print(f"Elapsed        : {total_sec:.2f} s")
    print(f"Throughput     : {rps:.1f} req/s")
    print(f"Success (200)  : {ok} ({100.0 - err_rate:.2f}%)")
    print(f"Error rate     : {err_rate:.2f}%")
    print(f"Status codes   : {status_counts}")
    print(f"Latency avg    : {statistics.mean(latencies):.1f} ms")
    print(f"Latency p50    : {percentile(latencies, 50):.1f} ms")
    print(f"Latency p95    : {percentile(latencies, 95):.1f} ms")
    print(f"Latency p99    : {percentile(latencies, 99):.1f} ms")


if __name__ == "__main__":
    main()
