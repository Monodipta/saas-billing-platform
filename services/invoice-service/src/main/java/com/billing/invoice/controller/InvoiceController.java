package com.billing.invoice.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.billing.invoice.dto.InvoiceDtos.GenerateInvoiceRequest;
import com.billing.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.billing.invoice.service.BillingSagaService;
import com.billing.shared.security.SecurityHeaders;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/invoices")
@RequiredArgsConstructor
public class InvoiceController {

    private final BillingSagaService billingSagaService;

    @GetMapping
    public ResponseEntity<List<InvoiceResponse>> listInvoices(
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role,
            @RequestParam(defaultValue = "false") boolean all) {
        if (all && SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role)) {
            return ResponseEntity.ok(billingSagaService.listAllInvoices());
        }
        return ResponseEntity.ok(billingSagaService.listInvoicesForTenant(tenantId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<InvoiceResponse> getInvoice(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        boolean isAdmin = SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role);
        return ResponseEntity.ok(billingSagaService.getInvoice(id, tenantId, isAdmin));
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        boolean isAdmin = SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role);
        byte[] pdf = billingSagaService.getInvoicePdf(id, tenantId, isAdmin);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=invoice-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping("/generate")
    public ResponseEntity<InvoiceResponse> generateInvoice(
            @RequestHeader(value = SecurityHeaders.CORRELATION_ID, required = false) String correlationId,
            @Valid @RequestBody GenerateInvoiceRequest request) {
        InvoiceResponse response = billingSagaService.generateInvoiceAndStartSaga(request, correlationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
