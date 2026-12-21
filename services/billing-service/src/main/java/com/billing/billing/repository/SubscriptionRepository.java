package com.billing.billing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.billing.entity.Subscription;
import com.billing.billing.entity.SubscriptionStatus;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    List<Subscription> findByTenantIdOrderByCreatedAtDesc(String tenantId);
    Optional<Subscription> findByIdAndTenantId(UUID id, String tenantId);
    List<Subscription> findByStatusIn(List<SubscriptionStatus> statuses);
    List<Subscription> findAllByOrderByCreatedAtDesc();
}
