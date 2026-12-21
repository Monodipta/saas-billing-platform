package com.billing.billing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.billing.entity.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    List<AuditLog> findBySubscriptionIdAndTenantIdOrderByCreatedAtDesc(UUID subscriptionId, String tenantId);
    List<AuditLog> findAllByOrderByCreatedAtDesc();
}
