package com.billing.invoice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.RestTemplate;

import com.billing.invoice.dto.InvoiceDtos.GenerateInvoiceRequest;
import com.billing.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.billing.invoice.entity.Invoice;
import com.billing.invoice.entity.InvoiceLineItem;
import com.billing.invoice.entity.InvoiceStatus;
import com.billing.invoice.entity.SagaInstance;
import com.billing.invoice.entity.SagaStatus;
import com.billing.invoice.repository.InvoiceRepository;
import com.billing.invoice.repository.SagaInstanceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

class BillingSagaServiceTest {

    private InvoiceRepository invoiceRepository;
    private SagaInstanceRepository sagaRepository;
    private PdfGenerationService pdfGenerationService;
    private BillingSagaService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        invoiceRepository = mock(InvoiceRepository.class);
        sagaRepository = mock(SagaInstanceRepository.class);
        pdfGenerationService = new PdfGenerationService();
        RestTemplate restTemplate = mock(RestTemplate.class);
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);

        service = new BillingSagaService(
                invoiceRepository,
                sagaRepository,
                new InvoiceCalculationService(),
                pdfGenerationService,
                restTemplate,
                kafkaTemplate,
                new ObjectMapper(),
                "http://usage-aggregator",
                "http://payment-service",
                false);
    }

    @Test
    void returnsExistingInvoiceWithoutCreatingDuplicate() {
        UUID existingId = UUID.randomUUID();
        Invoice existing = Invoice.builder()
                .id(existingId)
                .invoiceNumber("INV-202612-ACME-001")
                .tenantId("tenant-acme")
                .subscriptionId(UUID.randomUUID())
                .billingCycle("2026-12")
                .planCode("PRO")
                .baseAmountCents(9900L)
                .totalAmountCents(9900L)
                .status(InvoiceStatus.PAID)
                .dueDate(LocalDate.now())
                .build();

        when(invoiceRepository.findByTenantIdAndBillingCycle("tenant-acme", "2026-12"))
                .thenReturn(Optional.of(existing));

        GenerateInvoiceRequest req = new GenerateInvoiceRequest(
                "tenant-acme", existing.getSubscriptionId(), "2026-12", "PRO",
                9900L, 100_000L, 50L, 100L, 100L, 50_000L, 40L, false, false);

        InvoiceResponse res = service.generateInvoiceAndStartSaga(req, "corr-dup");

        assertEquals(existingId, res.id());
        assertEquals("INV-202612-ACME-001", res.invoiceNumber());
        verify(invoiceRepository, never()).save(any());
        verify(sagaRepository, never()).save(any());
    }

    @Test
    void compensatesInvoiceAndSagaOnPaymentFailure() {
        UUID invoiceId = UUID.randomUUID();
        Invoice invoice = Invoice.builder()
                .id(invoiceId)
                .status(InvoiceStatus.OPEN)
                .build();
        SagaInstance saga = SagaInstance.builder()
                .id(UUID.randomUUID())
                .invoiceId(invoiceId)
                .status(SagaStatus.PAYMENT_REQUESTED)
                .currentStep("CHARGE_PAYMENT_SERVICE")
                .build();

        when(invoiceRepository.findById(invoiceId)).thenReturn(Optional.of(invoice));
        when(sagaRepository.findFirstByInvoiceIdOrderByCreatedAtDesc(invoiceId)).thenReturn(Optional.of(saga));

        service.handlePaymentFailed(invoiceId, "Insufficient funds", "corr-fail");

        assertEquals(InvoiceStatus.PAYMENT_FAILED, invoice.getStatus());
        assertEquals(SagaStatus.FAILED_COMPENSATED, saga.getStatus());
        assertEquals("Insufficient funds", saga.getFailureReason());
        verify(invoiceRepository).save(invoice);
        verify(sagaRepository).save(saga);
    }

    @Test
    void generatesValidNonEmptyPdfBytes() {
        Invoice invoice = Invoice.builder()
                .invoiceNumber("INV-202612-TEST-123")
                .tenantId("tenant-acme")
                .billingCycle("2026-12")
                .planCode("PRO")
                .status(InvoiceStatus.PAID)
                .dueDate(LocalDate.of(2026, 12, 31))
                .baseAmountCents(9900L)
                .apiOverageCents(150L)
                .totalAmountCents(10_050L)
                .apiCallsUsed(102_500L)
                .storageGbUsed(42L)
                .build();
        invoice.getLineItems().add(InvoiceLineItem.builder()
                .invoice(invoice).description("PRO Base Plan").quantity(1L)
                .unitPriceCents(9900L).amountCents(9900L).build());

        byte[] pdf = pdfGenerationService.generateInvoicePdf(invoice);
        assertTrue(pdf.length > 500);
        // Verify PDF magic header "%PDF"
        assertEquals('%', (char) pdf[0]);
        assertEquals('P', (char) pdf[1]);
        assertEquals('D', (char) pdf[2]);
        assertEquals('F', (char) pdf[3]);
    }
}
