"""FastAPI Notification Service consuming Kafka billing-events and payment-events."""

import json
import logging
import os
import threading
import time
import uuid
from contextlib import asynccontextmanager
from typing import Optional

from fastapi import FastAPI, Header, HTTPException, Query
from kafka import KafkaConsumer

from app.formatter import format_notification
from app.store import init_schema, list_notifications, save_notification

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
)
logger = logging.getLogger("notification-service")

_stop_event = threading.Event()


def _consume_kafka_loop() -> None:
    bootstrap = os.getenv("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092")
    topics = ["billing-events", "payment-events"]
    group_id = os.getenv("KAFKA_GROUP_ID", "notification-service-group")

    while not _stop_event.is_set():
        consumer = None
        try:
            logger.info("Connecting Kafka consumer to %s topics=%s", bootstrap, topics)
            consumer = KafkaConsumer(
                *topics,
                bootstrap_servers=bootstrap.split(","),
                group_id=group_id,
                auto_offset_reset="earliest",
                enable_auto_commit=True,
                value_deserializer=lambda v: json.loads(v.decode("utf-8")),
                consumer_timeout_ms=1000,
            )
            logger.info("Kafka consumer connected and listening.")
            while not _stop_event.is_set():
                for message in consumer:
                    if _stop_event.is_set():
                        break
                    event = message.value
                    event_id = str(event.get("eventId") or uuid.uuid4())
                    event_type = str(event.get("eventType", "billing.event"))
                    tenant_id = str(event.get("tenantId", "unknown"))
                    corr_id = event.get("correlationId")
                    formatted = format_notification(event)

                    inserted = save_notification(
                        event_id=event_id,
                        event_type=event_type,
                        tenant_id=tenant_id,
                        channel=formatted["channel"],
                        subject=formatted["subject"],
                        body=formatted["body"],
                        correlation_id=corr_id,
                    )
                    if inserted:
                        logger.info(
                            "[MOCK %s] tenant=%s event=%s subject=%s",
                            formatted["channel"],
                            tenant_id,
                            event_type,
                            formatted["subject"],
                        )
        except Exception as exc:
            logger.warning("Kafka loop error (%s); retrying in 5s...", exc)
            time.sleep(5)
        finally:
            if consumer is not None:
                try:
                    consumer.close()
                except Exception:
                    pass


@asynccontextmanager
async def lifespan(_: FastAPI):
    for attempt in range(1, 15):
        try:
            init_schema()
            break
        except Exception as exc:
            logger.warning("DB init attempt %d failed: %s; retrying...", attempt, exc)
            time.sleep(2)

    kafka_enabled = os.getenv("KAFKA_ENABLED", "true").lower() == "true"
    thread = None
    if kafka_enabled:
        thread = threading.Thread(target=_consume_kafka_loop, daemon=True)
        thread.start()

    yield

    _stop_event.set()
    if thread is not None:
        thread.join(timeout=3)


app = FastAPI(
    title="Notification Service",
    description="Polyglot Python/FastAPI service consuming billing & payment events from Kafka.",
    version="1.0.0",
    lifespan=lifespan,
)


@app.get("/health")
@app.get("/actuator/health")
def health():
    return {"status": "UP", "service": "notification-service"}


@app.get("/api/notifications")
def get_notifications(
    x_tenant_id: Optional[str] = Header(default=None, alias="X-Tenant-ID"),
    x_user_role: Optional[str] = Header(default=None, alias="X-User-Role"),
    all_tenants: bool = Query(default=False, alias="all"),
    limit: int = Query(default=100, ge=1, le=500),
):
    is_admin = x_user_role == "PLATFORM_ADMIN"
    try:
        tenant_filter = None if (all_tenants and is_admin) else x_tenant_id
        return list_notifications(tenant_id=tenant_filter, limit=limit)
    except Exception as exc:
        logger.error("Failed to fetch notifications: %s", exc)
        raise HTTPException(status_code=500, detail="Unable to load notifications")
