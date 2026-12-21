package com.billing.invoice.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.billing.invoice.dto.InvoiceDtos.SagaResponse;
import com.billing.invoice.service.BillingSagaService;
import com.billing.shared.security.SecurityHeaders;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/sagas")
@RequiredArgsConstructor
public class SagaController {

    private final BillingSagaService billingSagaService;

    @GetMapping
    public ResponseEntity<List<SagaResponse>> listSagas(
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role) {
        boolean isAdmin = SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role);
        return ResponseEntity.ok(billingSagaService.listSagas(tenantId, isAdmin));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SagaResponse> getSaga(@PathVariable UUID id) {
        return ResponseEntity.ok(billingSagaService.getSaga(id));
    }
}
