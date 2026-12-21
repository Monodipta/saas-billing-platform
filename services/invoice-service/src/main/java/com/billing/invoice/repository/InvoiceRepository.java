package com.billing.invoice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.invoice.entity.Invoice;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    Optional<Invoice> findByTenantIdAndBillingCycle(String tenantId, String billingCycle);
    Optional<Invoice> findByIdAndTenantId(UUID id, String tenantId);
    List<Invoice> findByTenantIdOrderByCreatedAtDesc(String tenantId);
    List<Invoice> findAllByOrderByCreatedAtDesc();
}
