"""Formats raw billing and payment Kafka events into human-readable alerts."""

from typing import Any, Dict


def format_notification(event: Dict[str, Any]) -> Dict[str, str]:
    event_type = str(event.get("eventType", "billing.event"))
    tenant_id = str(event.get("tenantId", "unknown"))

    if event_type == "invoice.generated":
        amount = int(event.get("amountCents", 0)) / 100.0
        cycle = event.get("billingCycle", "")
        inv_num = event.get("invoiceNumber", "")
        return {
            "channel": "EMAIL",
            "subject": f"Invoice {inv_num} generated (${amount:.2f})",
            "body": f"Your invoice for billing cycle {cycle} totaling ${amount:.2f} is ready for download.",
        }

    if event_type == "payment.succeeded":
        amount = int(event.get("amountCents", 0)) / 100.0
        return {
            "channel": "EMAIL",
            "subject": f"Payment received (${amount:.2f})",
            "body": f"Thank you! Payment of ${amount:.2f} succeeded for tenant {tenant_id}.",
        }

    if event_type == "payment.failed":
        reason = event.get("failureReason") or "Card declined"
        return {
            "channel": "EMAIL",
            "subject": "Action required: Payment failed",
            "body": f"Payment attempt failed for tenant {tenant_id}: {reason}. We will retry automatically.",
        }

    if event_type == "plan.upgraded":
        return {
            "channel": "EMAIL",
            "subject": f"Plan upgraded to {event.get('toPlan', 'new tier')}",
            "body": f"Upgraded from {event.get('fromPlan', '')} to {event.get('toPlan', '')}.",
        }

    if event_type == "plan.downgrade_scheduled":
        return {
            "channel": "EMAIL",
            "subject": f"Downgrade scheduled to {event.get('targetPlan', '')}",
            "body": f"Your plan change takes effect at the next renewal ({event.get('effectiveAt', '')}).",
        }

    if event_type == "subscription.past_due":
        return {
            "channel": "EMAIL",
            "subject": "Subscription past due",
            "body": f"Attempt {event.get('attempts', 1)}/{event.get('maxAttempts', 3)} failed. Please update your payment method.",
        }

    if event_type == "subscription.canceled":
        return {
            "channel": "EMAIL",
            "subject": "Subscription canceled",
            "body": f"Your subscription for tenant {tenant_id} has been canceled.",
        }

    return {
        "channel": "LOG",
        "subject": f"Billing event: {event_type}",
        "body": f"Processed event {event_type} for tenant {tenant_id}.",
    }
