package com.billing.billing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.billing.billing.dto.BillingDtos.ChangePlanRequest;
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
import com.billing.shared.exception.ResourceNotFoundException;

@ExtendWith(MockitoExtension.class)
class SubscriptionServiceTest {

    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private PlanRepository planRepository;
    @Mock
    private PlanService planService;
    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private BillingEventProducer eventProducer;

    private SubscriptionService subscriptionService;

    private Plan starterPlan;
    private PlanVersion starterV1;
    private Plan proPlan;
    private PlanVersion proV1;
    private Subscription activeSub;

    @BeforeEach
    void setUp() {
        subscriptionService = new SubscriptionService(
                subscriptionRepository,
                planRepository,
                planService,
                auditLogRepository,
                new SubscriptionStateMachine(),
                new ProrationService(),
                eventProducer,
                3);

        starterPlan = Plan.builder().id(UUID.randomUUID()).code("STARTER").name("Starter").currentVersion(1).build();
        starterV1 = PlanVersion.builder()
                .plan(starterPlan).version(1).priceCents(2900L).billingInterval(BillingInterval.MONTHLY)
                .includedApiCalls(10_000L).includedStorageGb(10).includedSeats(5).build();

        proPlan = Plan.builder().id(UUID.randomUUID()).code("PRO").name("Pro").currentVersion(1).build();
        proV1 = PlanVersion.builder()
                .plan(proPlan).version(1).priceCents(9900L).billingInterval(BillingInterval.MONTHLY)
                .includedApiCalls(100_000L).includedStorageGb(100).includedSeats(25).build();

        activeSub = Subscription.builder()
                .id(UUID.randomUUID())
                .tenantId("tenant-acme")
                .plan(starterPlan)
                .planVersion(1)
                .status(SubscriptionStatus.ACTIVE)
                .currentPeriodStart(LocalDateTime.now().minusDays(15))
                .currentPeriodEnd(LocalDateTime.now().plusDays(15))
                .failedPaymentAttempts(0)
                .build();
    }

    @Test
    void enforcesTenantIsolationOnGetSubscription() {
        when(subscriptionRepository.findByIdAndTenantId(activeSub.getId(), "tenant-other"))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> subscriptionService.getSubscription(activeSub.getId(), "tenant-other"));
    }

    @Test
    void upgradesPlanImmediatelyWithProrationAndAuditLog() {
        when(subscriptionRepository.findByIdAndTenantId(activeSub.getId(), "tenant-acme"))
                .thenReturn(Optional.of(activeSub));
        when(planService.getPlanVersion(starterPlan.getId(), 1)).thenReturn(starterV1);
        when(planRepository.findById(proPlan.getId())).thenReturn(Optional.of(proPlan));
        when(planService.getPlanVersion(proPlan.getId(), 1)).thenReturn(proV1);
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));

        SubscriptionResponse res = subscriptionService.upgradeSubscription(
                activeSub.getId(), "tenant-acme", new ChangePlanRequest(proPlan.getId(), "Need more API calls"),
                "user-1", "corr-1");

        assertEquals("PRO", res.planCode());
        assertEquals(9900L, res.priceCents());
        assertTruePositive(res.prorationChargeCents());
        verify(auditLogRepository).save(any(AuditLog.class));
        verify(eventProducer).publish(eq("plan.upgraded"), eq("tenant-acme"), eq(activeSub.getId()), any(), eq("corr-1"));
    }

    @Test
    void schedulesDowngradeForNextCycle() {
        activeSub.setPlan(proPlan);
        when(subscriptionRepository.findByIdAndTenantId(activeSub.getId(), "tenant-acme"))
                .thenReturn(Optional.of(activeSub));
        when(planService.getPlanVersion(proPlan.getId(), 1)).thenReturn(proV1);
        when(planRepository.findById(starterPlan.getId())).thenReturn(Optional.of(starterPlan));
        when(planService.getPlanVersion(starterPlan.getId(), 1)).thenReturn(starterV1);
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));

        SubscriptionResponse res = subscriptionService.downgradeSubscription(
                activeSub.getId(), "tenant-acme", new ChangePlanRequest(starterPlan.getId(), "Downsizing"),
                "user-1", "corr-2");

        assertEquals("PRO", res.planCode()); // stays on PRO until renewal
        assertEquals(starterPlan.getId(), res.pendingPlanId());
        assertEquals(1, res.pendingPlanVersion());
    }

    @Test
    void sagaPaymentFailureTransitionsToPastDueThenCanceledAtMaxAttempts() {
        when(subscriptionRepository.findById(activeSub.getId())).thenReturn(Optional.of(activeSub));
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));

        subscriptionService.handlePaymentFailed(activeSub.getId(), "Card declined", "saga-1");
        assertEquals(SubscriptionStatus.PAST_DUE, activeSub.getStatus());
        assertEquals(1, activeSub.getFailedPaymentAttempts());

        subscriptionService.handlePaymentFailed(activeSub.getId(), "Insufficient funds", "saga-2");
        assertEquals(SubscriptionStatus.PAST_DUE, activeSub.getStatus());
        assertEquals(2, activeSub.getFailedPaymentAttempts());

        subscriptionService.handlePaymentFailed(activeSub.getId(), "Still declined", "saga-3");
        assertEquals(SubscriptionStatus.CANCELED, activeSub.getStatus());
        assertEquals(3, activeSub.getFailedPaymentAttempts());
        assertNotNull(activeSub.getCanceledAt());
    }

    private void assertTruePositive(long value) {
        if (value <= 0) {
            throw new AssertionError("Expected positive proration charge, got " + value);
        }
    }
}
