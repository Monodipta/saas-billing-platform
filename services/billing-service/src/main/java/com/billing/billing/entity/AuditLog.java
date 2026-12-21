package com.billing.billing.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Append-only immutable ledger capturing every subscription lifecycle transition.
 */
@Entity
@Table(name = "audit_logs", schema = "billing")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 100)
    private String tenantId;

    @Column(name = "subscription_id", nullable = false)
    private UUID subscriptionId;

    @Column(name = "from_state", length = 30)
    private String fromState;

    @Column(name = "to_state", nullable = false, length = 30)
    private String toState;

    @Column(nullable = false, length = 60)
    private String action;

    @Column(length = 500)
    private String reason;

    @Column(name = "triggered_by", nullable = false, length = 150)
    private String triggeredBy;

    @Builder.Default
    @Column(name = "proration_cents", nullable = false)
    private Long prorationCents = 0L;

    @Column(name = "correlation_id", length = 100)
    private String correlationId;

    @Builder.Default
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
