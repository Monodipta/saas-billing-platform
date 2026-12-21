package com.billing.payment.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.payment.entity.WebhookEvent;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {
    boolean existsByWebhookEventId(String webhookEventId);
    List<WebhookEvent> findAllByOrderByReceivedAtDesc();
}
