"""PostgreSQL store for idempotent notification audit logs."""

import logging
import os
from typing import Any, Dict, List, Optional

import psycopg2
from psycopg2.extras import RealDictCursor

logger = logging.getLogger("notification-service.store")


def get_connection():
    return psycopg2.connect(
        host=os.getenv("DB_HOST", "127.0.0.1"),
        port=int(os.getenv("DB_PORT", "5432")),
        dbname=os.getenv("DB_NAME", "billing_platform"),
        user=os.getenv("DB_USER", "billing_user"),
        password=os.getenv("DB_PASSWORD", "rootpassword"),
    )


def init_schema() -> None:
    sql = """
    CREATE SCHEMA IF NOT EXISTS notification;
    CREATE TABLE IF NOT EXISTS notification.notification_log (
        id             UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
        event_id       VARCHAR(150) NOT NULL UNIQUE,
        event_type     VARCHAR(80)  NOT NULL,
        tenant_id      VARCHAR(100) NOT NULL,
        channel        VARCHAR(30)  NOT NULL,
        subject        VARCHAR(255) NOT NULL,
        body           TEXT         NOT NULL,
        status         VARCHAR(30)  NOT NULL DEFAULT 'SENT',
        correlation_id VARCHAR(100),
        created_at     TIMESTAMP    NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS idx_notif_tenant_id
        ON notification.notification_log(tenant_id);
    """
    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(sql)
        conn.commit()
    logger.info("Notification PostgreSQL schema initialized.")


def save_notification(
    event_id: str,
    event_type: str,
    tenant_id: str,
    channel: str,
    subject: str,
    body: str,
    correlation_id: Optional[str] = None,
) -> bool:
    sql = """
    INSERT INTO notification.notification_log
        (event_id, event_type, tenant_id, channel, subject, body, status, correlation_id)
    VALUES (%s, %s, %s, %s, %s, %s, 'SENT', %s)
    ON CONFLICT (event_id) DO NOTHING
    """
    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(sql, (event_id, event_type, tenant_id, channel, subject, body, correlation_id))
            inserted = cur.rowcount > 0
        conn.commit()
    return inserted


def list_notifications(tenant_id: Optional[str] = None, limit: int = 100) -> List[Dict[str, Any]]:
    with get_connection() as conn:
        with conn.cursor(cursor_factory=RealDictCursor) as cur:
            if tenant_id:
                cur.execute(
                    """
                    SELECT id::text, event_id, event_type, tenant_id, channel, subject, body,
                           status, correlation_id, created_at::text
                    FROM notification.notification_log
                    WHERE tenant_id = %s
                    ORDER BY created_at DESC
                    LIMIT %s
                    """,
                    (tenant_id, limit),
                )
            else:
                cur.execute(
                    """
                    SELECT id::text, event_id, event_type, tenant_id, channel, subject, body,
                           status, correlation_id, created_at::text
                    FROM notification.notification_log
                    ORDER BY created_at DESC
                    LIMIT %s
                    """,
                    (limit,),
                )
            return [dict(row) for row in cur.fetchall()]
