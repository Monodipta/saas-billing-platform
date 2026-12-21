package com.billing.billing.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "plan_versions", schema = "billing")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    @Column(nullable = false)
    private Integer version;

    @Column(name = "price_cents", nullable = false)
    private Long priceCents;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_interval", nullable = false, length = 20)
    private BillingInterval billingInterval;

    @Column(name = "included_api_calls", nullable = false)
    private Long includedApiCalls;

    @Builder.Default
    @Column(name = "api_call_overage_cents_per_1k", nullable = false)
    private Long apiCallOverageCentsPer1k = 0L;

    @Column(name = "included_storage_gb", nullable = false)
    private Integer includedStorageGb;

    @Builder.Default
    @Column(name = "storage_overage_cents_per_gb", nullable = false)
    private Long storageOverageCentsPerGb = 0L;

    @Builder.Default
    @Column(name = "included_seats", nullable = false)
    private Integer includedSeats = 5;

    @Builder.Default
    @Column(name = "effective_from", nullable = false)
    private LocalDateTime effectiveFrom = LocalDateTime.now();
}
