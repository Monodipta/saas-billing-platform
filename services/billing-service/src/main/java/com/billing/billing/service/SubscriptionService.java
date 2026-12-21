package com.billing.billing.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.billing.billing.dto.BillingDtos.AuditLogResponse;
import com.billing.billing.dto.BillingDtos.CancelSubscriptionRequest;
import com.billing.billing.dto.BillingDtos.ChangePlanRequest;
import com.billing.billing.dto.BillingDtos.CreateSubscriptionRequest;
import com.billing.billing.dto.BillingDtos.SubscriptionResponse;
import com.billing.billing.entity.AuditLog;
import com.billing.billing.entity.BillingInterval;
import com.billing.billing.entity.Plan;
import com.billing.billing.entity.PlanVersion;
import com.billing.billing.entity.Subscription;
import com.billing.billing.entity.SubscriptionStatus;
import com.billing.billing.kafka.BillingEventProducer;
import com.billing.billing.repository.AuditLogRepository;
import com.billing.billing.repository.PlanRepository;
import com.billing.billing.repository.SubscriptionRepository;
import com.billing.billing.statemachine.SubscriptionStateMachine;
import com.billing.shared.exception.BadRequestException;
import com.billing.shared.exception.ResourceNotFoundException;

@Service
@Transactional
public class SubscriptionService {

    private final SubscriptionRepository subscriptionRepository;
    private final PlanRepository planRepository;
    private final PlanService planService;
    private final AuditLogRepository auditLogRepository;
    private final SubscriptionStateMachine stateMachine;
    private final ProrationService prorationService;
    private final BillingEventProducer eventProducer;
    private final int maxFailedPaymentAttempts;

    public SubscriptionService(
            SubscriptionRepository subscriptionRepository,
            PlanRepository planRepository,
            PlanService planService,
            AuditLogRepository auditLogRepository,
            SubscriptionStateMachine stateMachine,
            ProrationService prorationService,
            BillingEventProducer eventProducer,
            @Value("${app.billing.max-failed-payment-attempts:3}") int maxFailedPaymentAttempts) {
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.planService = planService;
        this.auditLogRepository = auditLogRepository;
        this.stateMachine = stateMachine;
        this.prorationService = prorationService;
        this.eventProducer = eventProducer;
        this.maxFailedPaymentAttempts = maxFailedPaymentAttempts;
    }

    public SubscriptionResponse createSubscription(
            String tenantId, CreateSubscriptionRequest request, String actor, String correlationId) {
        Plan plan = planRepository.findById(request.planId())
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + request.planId()));
        PlanVersion version = planService.getPlanVersion(plan.getId(), plan.getCurrentVersion());

        LocalDateTime now = LocalDateTime.now();
        boolean hasTrial = request.trialDays() > 0;
        SubscriptionStatus initialStatus = hasTrial ? SubscriptionStatus.TRIALING : SubscriptionStatus.ACTIVE;
        LocalDateTime periodEnd = version.getBillingInterval() == BillingInterval.YEARLY
                ? now.plusYears(1)
                : now.plusMonths(1);

        Subscription subscription = Subscription.builder()
                .tenantId(tenantId)
                .plan(plan)
                .planVersion(version.getVersion())
                .status(initialStatus)
                .currentPeriodStart(now)
                .currentPeriodEnd(periodEnd)
                .trialEnd(hasTrial ? now.plusDays(request.trialDays()) : null)
                .failedPaymentAttempts(0)
                .createdAt(now)
                .updatedAt(now)
                .build();

        Subscription saved = subscriptionRepository.save(subscription);
        recordAudit(tenantId, saved.getId(), null, initialStatus.name(), "SUBSCRIPTION_CREATED",
                "Subscribed to plan " + plan.getCode() + " v" + version.getVersion(), actor, 0L, correlationId);

        eventProducer.publish("subscription.created", tenantId, saved.getId(),
                Map.of("planCode", plan.getCode(), "status", initialStatus.name()), correlationId);

        return toResponse(saved, version, 0L);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> getTenantSubscriptions(String tenantId) {
        return subscriptionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(sub -> toResponse(sub, planService.getPlanVersion(sub.getPlan().getId(), sub.getPlanVersion()), 0L))
                .toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionResponse getSubscription(UUID subscriptionId, String tenantId) {
        Subscription sub = subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found: " + subscriptionId));
        return toResponse(sub, planService.getPlanVersion(sub.getPlan().getId(), sub.getPlanVersion()), 0L);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> listAllSubscriptions() {
        return subscriptionRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(sub -> toResponse(sub, planService.getPlanVersion(sub.getPlan().getId(), sub.getPlanVersion()), 0L))
                .toList();
    }

    public SubscriptionResponse upgradeSubscription(
            UUID subscriptionId, String tenantId, ChangePlanRequest request, String actor, String correlationId) {
        Subscription sub = subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found: " + subscriptionId));

        if (sub.getStatus() == SubscriptionStatus.CANCELED) {
            throw new BadRequestException("Cannot upgrade a canceled subscription");
        }

        PlanVersion currentVersion = planService.getPlanVersion(sub.getPlan().getId(), sub.getPlanVersion());
        Plan newPlan = planRepository.findById(request.newPlanId())
                .orElseThrow(() -> new ResourceNotFoundException("Target plan not found: " + request.newPlanId()));
        PlanVersion newVersion = planService.getPlanVersion(newPlan.getId(), newPlan.getCurrentVersion());

        if (newVersion.getPriceCents() <= currentVersion.getPriceCents()) {
            throw new BadRequestException("Target plan price must be higher for an upgrade; use downgrade instead");
        }

        long prorationCharge = prorationService.calculateUpgradeChargeCents(
                currentVersion.getPriceCents(),
                newVersion.getPriceCents(),
                sub.getCurrentPeriodStart(),
                sub.getCurrentPeriodEnd(),
                LocalDateTime.now());

        String oldCode = sub.getPlan().getCode();
        sub.setPlan(newPlan);
        sub.setPlanVersion(newVersion.getVersion());
        sub.setPendingPlanId(null);
        sub.setPendingPlanVersion(null);
        sub.setUpdatedAt(LocalDateTime.now());

        Subscription saved = subscriptionRepository.save(sub);
        recordAudit(tenantId, saved.getId(), saved.getStatus().name(), saved.getStatus().name(), "PLAN_UPGRADED",
                request.reason() != null ? request.reason() : "Upgraded from " + oldCode + " to " + newPlan.getCode(),
                actor, prorationCharge, correlationId);

        eventProducer.publish("plan.upgraded", tenantId, saved.getId(),
                Map.of("fromPlan", oldCode, "toPlan", newPlan.getCode(), "prorationCents", prorationCharge),
                correlationId);

        return toResponse(saved, newVersion, prorationCharge);
    }

    public SubscriptionResponse downgradeSubscription(
            UUID subscriptionId, String tenantId, ChangePlanRequest request, String actor, String correlationId) {
        Subscription sub = subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found: " + subscriptionId));

        if (sub.getStatus() == SubscriptionStatus.CANCELED) {
            throw new BadRequestException("Cannot downgrade a canceled subscription");
        }

        PlanVersion currentVersion = planService.getPlanVersion(sub.getPlan().getId(), sub.getPlanVersion());
        Plan newPlan = planRepository.findById(request.newPlanId())
                .orElseThrow(() -> new ResourceNotFoundException("Target plan not found: " + request.newPlanId()));
        PlanVersion newVersion = planService.getPlanVersion(newPlan.getId(), newPlan.getCurrentVersion());

        if (newVersion.getPriceCents() >= currentVersion.getPriceCents()) {
            throw new BadRequestException("Target plan price must be lower for a downgrade; use upgrade instead");
        }

        // Scheduled for next billing cycle (FR4)
        sub.setPendingPlanId(newPlan.getId());
        sub.setPendingPlanVersion(newVersion.getVersion());
        sub.setUpdatedAt(LocalDateTime.now());

        Subscription saved = subscriptionRepository.save(sub);
        recordAudit(tenantId, saved.getId(), saved.getStatus().name(), saved.getStatus().name(),
                "PLAN_DOWNGRADE_SCHEDULED",
                request.reason() != null ? request.reason() : "Scheduled downgrade to " + newPlan.getCode(),
                actor, 0L, correlationId);

        eventProducer.publish("plan.downgrade_scheduled", tenantId, saved.getId(),
                Map.of("targetPlan", newPlan.getCode(), "effectiveAt", sub.getCurrentPeriodEnd().toString()),
                correlationId);

        return toResponse(saved, currentVersion, 0L);
    }

    public SubscriptionResponse cancelSubscription(
            UUID subscriptionId, String tenantId, CancelSubscriptionRequest request, String actor,
            String correlationId) {
        Subscription sub = subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found: " + subscriptionId));

        return applyTransition(sub, SubscriptionStatus.CANCELED, "SUBSCRIPTION_CANCELED",
                request != null && request.reason() != null ? request.reason() : "Canceled by tenant",
                actor, correlationId);
    }

    public SubscriptionResponse transitionStatus(
            UUID subscriptionId, SubscriptionStatus targetStatus, String reason, String actor, String correlationId) {
        Subscription sub = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found: " + subscriptionId));
        return applyTransition(sub, targetStatus, "STATUS_TRANSITION", reason, actor, correlationId);
    }

    /**
     * Saga participant handler for {@code payment.succeeded} events.
     * Moves TRIALING/PAST_DUE -> ACTIVE, resets failure counter, and applies any scheduled downgrade.
     */
    public void handlePaymentSucceeded(UUID subscriptionId, String correlationId) {
        subscriptionRepository.findById(subscriptionId).ifPresent(sub -> {
            if (sub.getStatus() == SubscriptionStatus.CANCELED) {
                return;
            }
            SubscriptionStatus from = sub.getStatus();
            sub.setFailedPaymentAttempts(0);

            if (sub.getPendingPlanId() != null) {
                Plan pendingPlan = planRepository.findById(sub.getPendingPlanId()).orElse(sub.getPlan());
                sub.setPlan(pendingPlan);
                sub.setPlanVersion(sub.getPendingPlanVersion());
                sub.setPendingPlanId(null);
                sub.setPendingPlanVersion(null);
            }

            if (stateMachine.canTransition(from, SubscriptionStatus.ACTIVE)) {
                sub.setStatus(SubscriptionStatus.ACTIVE);
            }
            sub.setUpdatedAt(LocalDateTime.now());
            subscriptionRepository.save(sub);

            recordAudit(sub.getTenantId(), sub.getId(), from.name(), sub.getStatus().name(),
                    "SAGA_PAYMENT_SUCCEEDED", "Payment confirmed; subscription active",
                    "payment-saga", 0L, correlationId);

            eventProducer.publish("subscription.activated", sub.getTenantId(), sub.getId(),
                    Map.of("fromState", from.name(), "toState", sub.getStatus().name()), correlationId);
        });
    }

    /**
     * Saga compensation handler for {@code payment.failed} events.
     * Moves subscription to PAST_DUE and auto-cancels after max failed attempts.
     */
    public void handlePaymentFailed(UUID subscriptionId, String reason, String correlationId) {
        subscriptionRepository.findById(subscriptionId).ifPresent(sub -> {
            if (sub.getStatus() == SubscriptionStatus.CANCELED) {
                return;
            }
            int attempts = sub.getFailedPaymentAttempts() + 1;
            sub.setFailedPaymentAttempts(attempts);

            SubscriptionStatus target = attempts >= maxFailedPaymentAttempts
                    ? SubscriptionStatus.CANCELED
                    : SubscriptionStatus.PAST_DUE;

            SubscriptionStatus from = sub.getStatus();
            if (from != target && stateMachine.canTransition(from, target)) {
                sub.setStatus(target);
            }
            if (sub.getStatus() == SubscriptionStatus.CANCELED) {
                sub.setCanceledAt(LocalDateTime.now());
            }
            sub.setUpdatedAt(LocalDateTime.now());
            subscriptionRepository.save(sub);

            recordAudit(sub.getTenantId(), sub.getId(), from.name(), sub.getStatus().name(),
                    "SAGA_PAYMENT_FAILED_COMPENSATION",
                    "Attempt " + attempts + "/" + maxFailedPaymentAttempts + ": "
                            + (reason != null ? reason : "payment declined"),
                    "payment-saga", 0L, correlationId);

            eventProducer.publish(
                    sub.getStatus() == SubscriptionStatus.CANCELED ? "subscription.canceled" : "subscription.past_due",
                    sub.getTenantId(),
                    sub.getId(),
                    Map.of("attempts", attempts, "maxAttempts", maxFailedPaymentAttempts),
                    correlationId);
        });
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getAuditLogsForSubscription(UUID subscriptionId, String tenantId) {
        return auditLogRepository
                .findBySubscriptionIdAndTenantIdOrderByCreatedAtDesc(subscriptionId, tenantId)
                .stream()
                .map(this::toAuditResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getAllAuditLogs() {
        return auditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toAuditResponse)
                .toList();
    }

    private SubscriptionResponse applyTransition(
            Subscription sub, SubscriptionStatus target, String action, String reason,
            String actor, String correlationId) {
        SubscriptionStatus from = sub.getStatus();
        stateMachine.validateTransition(from, target);

        sub.setStatus(target);
        if (target == SubscriptionStatus.CANCELED) {
            sub.setCanceledAt(LocalDateTime.now());
        } else if (target == SubscriptionStatus.ACTIVE) {
            sub.setFailedPaymentAttempts(0);
        }
        sub.setUpdatedAt(LocalDateTime.now());
        Subscription saved = subscriptionRepository.save(sub);

        recordAudit(saved.getTenantId(), saved.getId(), from.name(), target.name(), action, reason,
                actor, 0L, correlationId);

        eventProducer.publish("subscription." + target.name().toLowerCase(), saved.getTenantId(), saved.getId(),
                Map.of("fromState", from.name(), "toState", target.name(), "reason", reason != null ? reason : ""),
                correlationId);

        PlanVersion version = planService.getPlanVersion(saved.getPlan().getId(), saved.getPlanVersion());
        return toResponse(saved, version, 0L);
    }

    private void recordAudit(
            String tenantId, UUID subscriptionId, String fromState, String toState, String action,
            String reason, String triggeredBy, long prorationCents, String correlationId) {
        auditLogRepository.save(AuditLog.builder()
                .tenantId(tenantId)
                .subscriptionId(subscriptionId)
                .fromState(fromState)
                .toState(toState)
                .action(action)
                .reason(reason)
                .triggeredBy(triggeredBy)
                .prorationCents(prorationCents)
                .correlationId(correlationId)
                .createdAt(LocalDateTime.now())
                .build());
    }

    private SubscriptionResponse toResponse(Subscription sub, PlanVersion pv, long prorationChargeCents) {
        return new SubscriptionResponse(
                sub.getId(),
                sub.getTenantId(),
                sub.getPlan().getId(),
                sub.getPlan().getCode(),
                sub.getPlan().getName(),
                sub.getPlanVersion(),
                sub.getStatus().name(),
                pv.getPriceCents(),
                pv.getBillingInterval(),
                pv.getIncludedApiCalls(),
                pv.getApiCallOverageCentsPer1k(),
                pv.getIncludedStorageGb(),
                pv.getStorageOverageCentsPerGb(),
                sub.getPendingPlanId(),
                sub.getPendingPlanVersion(),
                sub.getCurrentPeriodStart(),
                sub.getCurrentPeriodEnd(),
                sub.getTrialEnd(),
                sub.getCanceledAt(),
                sub.getFailedPaymentAttempts(),
                prorationChargeCents);
    }

    private AuditLogResponse toAuditResponse(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getTenantId(),
                log.getSubscriptionId(),
                log.getFromState(),
                log.getToState(),
                log.getAction(),
                log.getReason(),
                log.getTriggeredBy(),
                log.getProrationCents(),
                log.getCorrelationId(),
                log.getCreatedAt());
    }
}
