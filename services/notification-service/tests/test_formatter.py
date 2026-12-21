import unittest

from app.formatter import format_notification


class TestNotificationFormatter(unittest.TestCase):
    def test_invoice_generated_format(self):
        result = format_notification(
            {
                "eventType": "invoice.generated",
                "tenantId": "tenant-acme",
                "invoiceNumber": "INV-202612-ACME-001",
                "amountCents": 10050,
                "billingCycle": "2026-12",
            }
        )
        self.assertEqual(result["channel"], "EMAIL")
        self.assertIn("$100.50", result["subject"])
        self.assertIn("2026-12", result["body"])

    def test_payment_failed_format(self):
        result = format_notification(
            {
                "eventType": "payment.failed",
                "tenantId": "tenant-beta",
                "failureReason": "Insufficient funds",
            }
        )
        self.assertEqual(result["channel"], "EMAIL")
        self.assertIn("Payment failed", result["subject"])
        self.assertIn("Insufficient funds", result["body"])

    def test_plan_upgraded_format(self):
        result = format_notification(
            {
                "eventType": "plan.upgraded",
                "tenantId": "tenant-acme",
                "fromPlan": "STARTER",
                "toPlan": "PRO",
            }
        )
        self.assertIn("PRO", result["subject"])
        self.assertIn("STARTER", result["body"])


if __name__ == "__main__":
    unittest.main()
