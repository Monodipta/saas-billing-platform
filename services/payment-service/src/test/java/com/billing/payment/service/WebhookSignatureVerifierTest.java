package com.billing.payment.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WebhookSignatureVerifierTest {

    private final WebhookSignatureVerifier verifier = new WebhookSignatureVerifier("whsec_test_secret");

    @Test
    void acceptsValidHexAndPrefixedSignature() {
        String body = "{\"webhookEventId\":\"evt-1\",\"eventType\":\"payment.succeeded\"}";
        String sig = verifier.computeSignature(body);

        assertTrue(verifier.verify(body, sig));
        assertTrue(verifier.verify(body, "sha256=" + sig));
    }

    @Test
    void rejectsTamperedPayloadOrWrongSignature() {
        String body = "{\"webhookEventId\":\"evt-1\",\"amountCents\":9900}";
        String sig = verifier.computeSignature(body);

        assertFalse(verifier.verify("{\"webhookEventId\":\"evt-1\",\"amountCents\":1}", sig));
        assertFalse(verifier.verify(body, "deadbeef"));
        assertFalse(verifier.verify(body, null));
    }
}
