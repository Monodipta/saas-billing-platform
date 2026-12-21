package com.billing.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.payment.entity.Payment;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    Optional<Payment> findByIdAndTenantId(UUID id, String tenantId);
    List<Payment> findByTenantIdOrderByCreatedAtDesc(String tenantId);
    List<Payment> findAllByOrderByCreatedAtDesc();
}
