package com.billing.payment.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.billing.payment.dto.PaymentDtos.ChargeRequest;
import com.billing.payment.dto.PaymentDtos.PaymentResponse;
import com.billing.payment.dto.PaymentDtos.WebhookAckResponse;
import com.billing.payment.entity.Payment;
import com.billing.payment.entity.PaymentStatus;
import com.billing.payment.entity.WebhookEvent;
import com.billing.payment.kafka.PaymentEventProducer;
import com.billing.payment.repository.PaymentRepository;
import com.billing.payment.repository.WebhookEventRepository;
import com.billing.shared.exception.BadRequestException;
import com.billing.shared.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookSignatureVerifier signatureVerifier;
    private final PaymentEventProducer eventProducer;
    private final ObjectMapper objectMapper;

    /**
     * Processes a mock gateway charge idempotently using {@code idempotencyKey}.
     * Emits {@code payment.succeeded} or {@code payment.failed} to Kafka to drive the Billing Saga.
     */
    public PaymentResponse processCharge(ChargeRequest request) {
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey());
        if (existing.isPresent()) {
            log.info("Idempotent charge hit for key={}", request.idempotencyKey());
            return toResponse(existing.get());
        }

        boolean succeeded = !request.simulateFailure();
        Payment payment = Payment.builder()
                .invoiceId(request.invoiceId())
                .tenantId(request.tenantId())
                .subscriptionId(request.subscriptionId())
                .amountCents(request.amountCents())
                .currency("USD")
                .status(succeeded ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED)
                .idempotencyKey(request.idempotencyKey())
                .gatewayRef("ch_mock_" + UUID.randomUUID().toString().substring(0, 12))
                .failureReason(succeeded ? null : "Mock gateway declined card")
                .attemptNumber(1)
                .createdAt(LocalDateTime.now())
                .build();

        Payment saved = paymentRepository.save(payment);
        eventProducer.publishPaymentOutcome(
                succeeded ? "payment.succeeded" : "payment.failed", saved, request.correlationId());
        return toResponse(saved);
    }

    /**
     * Handles incoming payment webhooks with constant-time HMAC-SHA256 verification
     * and DB-backed idempotency ({@code webhook_event_id} UNIQUE constraint).
     */
    public WebhookAckResponse handleWebhook(String rawBody, String signatureHeader) {
        if (!signatureVerifier.verify(rawBody, signatureHeader)) {
            throw new BadRequestException("Invalid webhook HMAC-SHA256 signature");
        }

        JsonNode node;
        try {
            node = objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new BadRequestException("Malformed webhook JSON payload");
        }

        String webhookEventId = node.path("webhookEventId").asText("");
        String eventType = node.path("eventType").asText("payment.succeeded");
        if (webhookEventId.isBlank()) {
            throw new BadRequestException("webhookEventId is required");
        }

        // Idempotency check: duplicate deliveries return 200 OK without reprocessing
        if (webhookEventRepository.existsByWebhookEventId(webhookEventId)) {
            log.info("Duplicate webhook ignored: webhookEventId={}", webhookEventId);
            return new WebhookAckResponse(webhookEventId, "duplicate_ignored", true, null);
        }

        WebhookEvent event = webhookEventRepository.save(WebhookEvent.builder()
                .webhookEventId(webhookEventId)
                .eventType(eventType)
                .payload(rawBody)
                .signatureValid(true)
                .processed(true)
                .receivedAt(LocalDateTime.now())
                .build());

        UUID invoiceId = UUID.fromString(node.path("invoiceId").asText());
        UUID subscriptionId = UUID.fromString(node.path("subscriptionId").asText());
        String tenantId = node.path("tenantId").asText();
        long amountCents = node.path("amountCents").asLong(0L);
        boolean failed = "payment.failed".equals(eventType);

        String idempotencyKey = "webhook-" + webhookEventId;
        Payment payment = paymentRepository.findByIdempotencyKey(idempotencyKey)
                .orElseGet(() -> paymentRepository.save(Payment.builder()
                        .invoiceId(invoiceId)
                        .tenantId(tenantId)
                        .subscriptionId(subscriptionId)
                        .amountCents(amountCents)
                        .currency("USD")
                        .status(failed ? PaymentStatus.FAILED : PaymentStatus.SUCCEEDED)
                        .idempotencyKey(idempotencyKey)
                        .gatewayRef("wh_" + event.getId().toString().substring(0, 12))
                        .failureReason(failed ? node.path("failureReason").asText("Webhook reported failure") : null)
                        .attemptNumber(1)
                        .createdAt(LocalDateTime.now())
                        .build()));

        eventProducer.publishPaymentOutcome(eventType, payment, node.path("correlationId").asText(null));
        return new WebhookAckResponse(webhookEventId, "processed", false, payment.getId());
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> listPayments(String tenantId, boolean allForAdmin) {
        List<Payment> list = allForAdmin
                ? paymentRepository.findAllByOrderByCreatedAtDesc()
                : paymentRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID id, String tenantId, boolean isAdmin) {
        Payment p = isAdmin
                ? paymentRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + id))
                : paymentRepository.findByIdAndTenantId(id, tenantId)
                        .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + id));
        return toResponse(p);
    }

    @Transactional(readOnly = true)
    public List<WebhookEvent> listWebhookEvents() {
        return webhookEventRepository.findAllByOrderByReceivedAtDesc();
    }

    private PaymentResponse toResponse(Payment p) {
        return new PaymentResponse(
                p.getId(),
                p.getInvoiceId(),
                p.getTenantId(),
                p.getSubscriptionId(),
                p.getAmountCents(),
                p.getCurrency(),
                p.getStatus().name(),
                p.getIdempotencyKey(),
                p.getGatewayRef(),
                p.getFailureReason(),
                p.getAttemptNumber(),
                p.getCreatedAt());
    }
}
