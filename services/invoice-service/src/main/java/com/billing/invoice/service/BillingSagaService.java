package com.billing.invoice.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import com.billing.invoice.dto.InvoiceDtos.GenerateInvoiceRequest;
import com.billing.invoice.dto.InvoiceDtos.InvoiceCalculationResult;
import com.billing.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.billing.invoice.dto.InvoiceDtos.LineItemDto;
import com.billing.invoice.dto.InvoiceDtos.SagaResponse;
import com.billing.invoice.entity.Invoice;
import com.billing.invoice.entity.InvoiceLineItem;
import com.billing.invoice.entity.InvoiceStatus;
import com.billing.invoice.entity.SagaInstance;
import com.billing.invoice.entity.SagaStatus;
import com.billing.invoice.repository.InvoiceRepository;
import com.billing.invoice.repository.SagaInstanceRepository;
import com.billing.shared.event.EventTopics;
import com.billing.shared.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Orchestrates the Billing Cycle Saga across {@code invoice-service},
 * {@code usage-aggregator}, {@code payment-service}, and {@code billing-service}.
 *
 * <pre>
 * 1. STARTED           -> Check idempotency (tenantId, billingCycle)
 * 2. INVOICE_CREATED   -> Persist invoice + line items, emit billing-events
 * 3. PAYMENT_REQUESTED -> Call payment-service via LoadBalancer (lb://payment-service)
 * 4a. COMPLETED        -> On payment.succeeded event -> mark invoice PAID
 * 4b. FAILED_COMPENSATED -> On payment.failed event (or RPC failure) -> mark invoice PAYMENT_FAILED
 * </pre>
 */
@Service
@Transactional
public class BillingSagaService {

    private static final Logger log = LoggerFactory.getLogger(BillingSagaService.class);

    private final InvoiceRepository invoiceRepository;
    private final SagaInstanceRepository sagaRepository;
    private final InvoiceCalculationService calculationService;
    private final PdfGenerationService pdfGenerationService;
    private final RestTemplate restTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String usageServiceUrl;
    private final String paymentServiceUrl;
    private final boolean kafkaEnabled;

    public BillingSagaService(
            InvoiceRepository invoiceRepository,
            SagaInstanceRepository sagaRepository,
            InvoiceCalculationService calculationService,
            PdfGenerationService pdfGenerationService,
            RestTemplate restTemplate,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.invoice.usage-service-url:http://usage-aggregator}") String usageServiceUrl,
            @Value("${app.invoice.payment-service-url:http://payment-service}") String paymentServiceUrl,
            @Value("${app.invoice.kafka-enabled:true}") boolean kafkaEnabled) {
        this.invoiceRepository = invoiceRepository;
        this.sagaRepository = sagaRepository;
        this.calculationService = calculationService;
        this.pdfGenerationService = pdfGenerationService;
        this.restTemplate = restTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.usageServiceUrl = usageServiceUrl;
        this.paymentServiceUrl = paymentServiceUrl;
        this.kafkaEnabled = kafkaEnabled;
    }

    public InvoiceResponse generateInvoiceAndStartSaga(GenerateInvoiceRequest request, String correlationId) {
        String corrId = (correlationId == null || correlationId.isBlank())
                ? UUID.randomUUID().toString()
                : correlationId;

        // Idempotency guarantee (ADR-008): return existing invoice if already generated for this cycle
        Optional<Invoice> existing = invoiceRepository
                .findByTenantIdAndBillingCycle(request.tenantId(), request.billingCycle());
        if (existing.isPresent()) {
            log.info("Idempotent hit: invoice already exists for tenant={} cycle={}",
                    request.tenantId(), request.billingCycle());
            return toResponse(existing.get());
        }

        SagaInstance saga = sagaRepository.save(SagaInstance.builder()
                .sagaType("BILLING_CYCLE")
                .tenantId(request.tenantId())
                .subscriptionId(request.subscriptionId())
                .billingCycle(request.billingCycle())
                .status(SagaStatus.STARTED)
                .currentStep("FETCH_USAGE")
                .correlationId(corrId)
                .build());

        long apiCallsUsed = request.apiCallsUsedOverride() != null
                ? request.apiCallsUsedOverride()
                : fetchUsageMetric(request.tenantId(), request.billingCycle(), "api_calls");
        long storageGbUsed = request.storageGbUsedOverride() != null
                ? request.storageGbUsedOverride()
                : fetchUsageMetric(request.tenantId(), request.billingCycle(), "storage_gb");

        InvoiceCalculationResult calc = calculationService.calculate(
                request.basePriceCents(),
                request.includedApiCalls(),
                request.apiCallOverageCentsPer1k(),
                apiCallsUsed,
                request.includedStorageGb(),
                request.storageOverageCentsPerGb(),
                storageGbUsed);

        String invoiceNumber = "INV-" + request.billingCycle().replace("-", "") + "-"
                + request.tenantId().toUpperCase().replaceAll("[^A-Z0-9]", "")
                        .substring(0, Math.min(8, request.tenantId().replaceAll("[^A-Za-z0-9]", "").length()))
                + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Invoice invoice = Invoice.builder()
                .invoiceNumber(invoiceNumber)
                .tenantId(request.tenantId())
                .subscriptionId(request.subscriptionId())
                .billingCycle(request.billingCycle())
                .planCode(request.planCode())
                .baseAmountCents(calc.baseAmountCents())
                .apiOverageCents(calc.apiOverageCents())
                .storageOverageCents(calc.storageOverageCents())
                .totalAmountCents(calc.totalAmountCents())
                .apiCallsUsed(apiCallsUsed)
                .storageGbUsed(storageGbUsed)
                .status(InvoiceStatus.OPEN)
                .dueDate(LocalDate.now().plusDays(14))
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        invoice.getLineItems().add(InvoiceLineItem.builder()
                .invoice(invoice)
                .description(request.planCode() + " Plan Base Subscription (" + request.billingCycle() + ")")
                .quantity(1L)
                .unitPriceCents(request.basePriceCents())
                .amountCents(calc.baseAmountCents())
                .build());

        if (calc.apiOverageCents() > 0) {
            invoice.getLineItems().add(InvoiceLineItem.builder()
                    .invoice(invoice)
                    .description("API Calls Overage (per 1,000 calls)")
                    .quantity(calc.apiOverageUnits1k())
                    .unitPriceCents(request.apiCallOverageCentsPer1k())
                    .amountCents(calc.apiOverageCents())
                    .build());
        }

        if (calc.storageOverageCents() > 0) {
            invoice.getLineItems().add(InvoiceLineItem.builder()
                    .invoice(invoice)
                    .description("Storage Overage (per GB)")
                    .quantity(calc.storageOverageGb())
                    .unitPriceCents(request.storageOverageCentsPerGb())
                    .amountCents(calc.storageOverageCents())
                    .build());
        }

        Invoice saved = invoiceRepository.save(invoice);

        saga.setInvoiceId(saved.getId());
        saga.setStatus(SagaStatus.INVOICE_CREATED);
        saga.setCurrentStep("INVOICE_PERSISTED");
        saga.setUpdatedAt(LocalDateTime.now());
        sagaRepository.save(saga);

        publishBillingEvent("invoice.generated", saved, corrId);

        if (request.triggerPayment()) {
            requestPaymentCharge(saved, saga, request.simulatePaymentFailure(), corrId);
        }

        return toResponse(saved);
    }

    public void handlePaymentSucceeded(UUID invoiceId, String correlationId) {
        invoiceRepository.findById(invoiceId).ifPresent(inv -> {
            inv.setStatus(InvoiceStatus.PAID);
            inv.setPaidAt(LocalDateTime.now());
            inv.setUpdatedAt(LocalDateTime.now());
            invoiceRepository.save(inv);
        });

        sagaRepository.findFirstByInvoiceIdOrderByCreatedAtDesc(invoiceId).ifPresent(saga -> {
            saga.setStatus(SagaStatus.COMPLETED);
            saga.setCurrentStep("PAYMENT_CONFIRMED");
            saga.setUpdatedAt(LocalDateTime.now());
            sagaRepository.save(saga);
        });
    }

    /**
     * Saga compensating step when payment fails.
     */
    public void handlePaymentFailed(UUID invoiceId, String reason, String correlationId) {
        invoiceRepository.findById(invoiceId).ifPresent(inv -> {
            inv.setStatus(InvoiceStatus.PAYMENT_FAILED);
            inv.setUpdatedAt(LocalDateTime.now());
            invoiceRepository.save(inv);
        });

        sagaRepository.findFirstByInvoiceIdOrderByCreatedAtDesc(invoiceId).ifPresent(saga -> {
            saga.setStatus(SagaStatus.FAILED_COMPENSATED);
            saga.setCurrentStep("COMPENSATED_PAYMENT_FAILED");
            saga.setFailureReason(reason != null ? reason : "Payment declined");
            saga.setUpdatedAt(LocalDateTime.now());
            sagaRepository.save(saga);
        });
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> listInvoicesForTenant(String tenantId) {
        return invoiceRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> listAllInvoices() {
        return invoiceRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID id, String tenantId, boolean isPlatformAdmin) {
        Invoice invoice = isPlatformAdmin
                ? invoiceRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id))
                : invoiceRepository.findByIdAndTenantId(id, tenantId)
                        .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
        return toResponse(invoice);
    }

    @Transactional(readOnly = true)
    public byte[] getInvoicePdf(UUID id, String tenantId, boolean isPlatformAdmin) {
        Invoice invoice = isPlatformAdmin
                ? invoiceRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id))
                : invoiceRepository.findByIdAndTenantId(id, tenantId)
                        .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
        return pdfGenerationService.generateInvoicePdf(invoice);
    }

    @Transactional(readOnly = true)
    public List<SagaResponse> listSagas(String tenantId, boolean isPlatformAdmin) {
        List<SagaInstance> list = isPlatformAdmin
                ? sagaRepository.findAllByOrderByCreatedAtDesc()
                : sagaRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        return list.stream().map(this::toSagaResponse).toList();
    }

    @Transactional(readOnly = true)
    public SagaResponse getSaga(UUID id) {
        SagaInstance saga = sagaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Saga not found: " + id));
        return toSagaResponse(saga);
    }

    private void requestPaymentCharge(Invoice invoice, SagaInstance saga, boolean simulateFailure, String corrId) {
        saga.setStatus(SagaStatus.PAYMENT_REQUESTED);
        saga.setCurrentStep("CHARGE_PAYMENT_SERVICE");
        saga.setUpdatedAt(LocalDateTime.now());
        sagaRepository.save(saga);

        Map<String, Object> chargePayload = new LinkedHashMap<>();
        chargePayload.put("invoiceId", invoice.getId().toString());
        chargePayload.put("tenantId", invoice.getTenantId());
        chargePayload.put("subscriptionId", invoice.getSubscriptionId().toString());
        chargePayload.put("amountCents", invoice.getTotalAmountCents());
        chargePayload.put("idempotencyKey", "invoice-charge-" + invoice.getId());
        chargePayload.put("simulateFailure", simulateFailure);
        chargePayload.put("correlationId", corrId);

        try {
            restTemplate.postForEntity(paymentServiceUrl + "/internal/payments/charge", chargePayload, String.class);
        } catch (Exception ex) {
            log.warn("Payment service call failed for invoice={}: {}", invoice.getId(), ex.getMessage());
            handlePaymentFailed(invoice.getId(), "Payment service unavailable: " + ex.getMessage(), corrId);
        }
    }

    @SuppressWarnings("unchecked")
    private long fetchUsageMetric(String tenantId, String billingCycle, String metric) {
        try {
            String url = usageServiceUrl + "/internal/usage/" + tenantId + "/" + billingCycle;
            Map<String, Object> totals = restTemplate.getForObject(url, Map.class);
            if (totals != null && totals.get(metric) instanceof Number n) {
                return n.longValue();
            }
        } catch (Exception ex) {
            log.warn("Could not fetch usage metric {} for tenant={}: {}", metric, tenantId, ex.getMessage());
        }
        return 0L;
    }

    private void publishBillingEvent(String eventType, Invoice invoice, String correlationId) {
        if (!kafkaEnabled) {
            return;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventId", UUID.randomUUID().toString());
            payload.put("eventType", eventType);
            payload.put("tenantId", invoice.getTenantId());
            payload.put("subscriptionId", invoice.getSubscriptionId().toString());
            payload.put("invoiceId", invoice.getId().toString());
            payload.put("invoiceNumber", invoice.getInvoiceNumber());
            payload.put("amountCents", invoice.getTotalAmountCents());
            payload.put("billingCycle", invoice.getBillingCycle());
            payload.put("correlationId", correlationId);
            payload.put("occurredAt", Instant.now().toString());
            kafkaTemplate.send(EventTopics.BILLING_EVENTS, invoice.getTenantId(),
                    objectMapper.writeValueAsString(payload));
        } catch (Exception ex) {
            log.warn("Failed to publish {} event for invoice={}: {}", eventType, invoice.getId(), ex.getMessage());
        }
    }

    private InvoiceResponse toResponse(Invoice inv) {
        List<LineItemDto> items = inv.getLineItems().stream()
                .map(li -> new LineItemDto(li.getId(), li.getDescription(), li.getQuantity(),
                        li.getUnitPriceCents(), li.getAmountCents()))
                .toList();
        return new InvoiceResponse(
                inv.getId(),
                inv.getInvoiceNumber(),
                inv.getTenantId(),
                inv.getSubscriptionId(),
                inv.getBillingCycle(),
                inv.getPlanCode(),
                inv.getBaseAmountCents(),
                inv.getApiOverageCents(),
                inv.getStorageOverageCents(),
                inv.getTotalAmountCents(),
                inv.getApiCallsUsed(),
                inv.getStorageGbUsed(),
                inv.getStatus().name(),
                inv.getDueDate(),
                inv.getPaidAt(),
                inv.getCreatedAt(),
                items);
    }

    private SagaResponse toSagaResponse(SagaInstance s) {
        return new SagaResponse(
                s.getId(),
                s.getSagaType(),
                s.getTenantId(),
                s.getSubscriptionId(),
                s.getInvoiceId(),
                s.getBillingCycle(),
                s.getStatus().name(),
                s.getCurrentStep(),
                s.getFailureReason(),
                s.getCorrelationId(),
                s.getCreatedAt(),
                s.getUpdatedAt());
    }
}
