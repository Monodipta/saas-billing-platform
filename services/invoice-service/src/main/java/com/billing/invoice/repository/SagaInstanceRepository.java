package com.billing.invoice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.invoice.entity.SagaInstance;

public interface SagaInstanceRepository extends JpaRepository<SagaInstance, UUID> {
    Optional<SagaInstance> findFirstByInvoiceIdOrderByCreatedAtDesc(UUID invoiceId);
    List<SagaInstance> findByTenantIdOrderByCreatedAtDesc(String tenantId);
    List<SagaInstance> findAllByOrderByCreatedAtDesc();
}
