package com.billing.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Verifies Stripe-style HMAC-SHA256 webhook signatures using constant-time comparison
 * ({@link MessageDigest#isEqual}) to prevent timing side-channel attacks.
 */
@Component
public class WebhookSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private final String webhookSecret;

    public WebhookSignatureVerifier(
            @Value("${app.payment.webhook-secret:whsec_dev_billing_platform_secret_key}") String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    public String computeSignature(String rawPayload) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] digest = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    public boolean verify(String rawPayload, String providedSignature) {
        if (rawPayload == null || providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        String normalized = providedSignature.startsWith("sha256=")
                ? providedSignature.substring(7)
                : providedSignature;
        String expected = computeSignature(rawPayload);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                normalized.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}
