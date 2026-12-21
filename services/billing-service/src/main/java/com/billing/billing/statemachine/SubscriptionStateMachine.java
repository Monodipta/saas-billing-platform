package com.billing.billing.statemachine;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.billing.billing.entity.SubscriptionStatus;
import com.billing.shared.exception.BadRequestException;

/**
 * Enforces valid subscription lifecycle transitions:
 * <pre>
 * TRIALING -> ACTIVE, PAST_DUE, CANCELED
 * ACTIVE   -> PAST_DUE, CANCELED
 * PAST_DUE -> ACTIVE, CANCELED
 * CANCELED -> (terminal)
 * </pre>
 */
@Component
public class SubscriptionStateMachine {

    private static final Map<SubscriptionStatus, Set<SubscriptionStatus>> ALLOWED_TRANSITIONS = Map.of(
            SubscriptionStatus.TRIALING, Set.of(
                    SubscriptionStatus.ACTIVE, SubscriptionStatus.PAST_DUE, SubscriptionStatus.CANCELED),
            SubscriptionStatus.ACTIVE, Set.of(
                    SubscriptionStatus.PAST_DUE, SubscriptionStatus.CANCELED),
            SubscriptionStatus.PAST_DUE, Set.of(
                    SubscriptionStatus.ACTIVE, SubscriptionStatus.CANCELED),
            SubscriptionStatus.CANCELED, Set.of());

    public boolean canTransition(SubscriptionStatus from, SubscriptionStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public void validateTransition(SubscriptionStatus from, SubscriptionStatus to) {
        if (!canTransition(from, to)) {
            throw new BadRequestException(
                    "Invalid subscription state transition from " + from + " to " + to);
        }
    }
}
