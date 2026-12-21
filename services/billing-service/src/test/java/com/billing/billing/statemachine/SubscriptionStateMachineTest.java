package com.billing.billing.statemachine;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.billing.billing.entity.SubscriptionStatus;
import com.billing.shared.exception.BadRequestException;

class SubscriptionStateMachineTest {

    private final SubscriptionStateMachine stateMachine = new SubscriptionStateMachine();

    @Test
    void allowsValidLifecycleTransitions() {
        assertTrue(stateMachine.canTransition(SubscriptionStatus.TRIALING, SubscriptionStatus.ACTIVE));
        assertTrue(stateMachine.canTransition(SubscriptionStatus.TRIALING, SubscriptionStatus.PAST_DUE));
        assertTrue(stateMachine.canTransition(SubscriptionStatus.TRIALING, SubscriptionStatus.CANCELED));
        assertTrue(stateMachine.canTransition(SubscriptionStatus.ACTIVE, SubscriptionStatus.PAST_DUE));
        assertTrue(stateMachine.canTransition(SubscriptionStatus.ACTIVE, SubscriptionStatus.CANCELED));
        assertTrue(stateMachine.canTransition(SubscriptionStatus.PAST_DUE, SubscriptionStatus.ACTIVE));
        assertTrue(stateMachine.canTransition(SubscriptionStatus.PAST_DUE, SubscriptionStatus.CANCELED));
        assertDoesNotThrow(() -> stateMachine.validateTransition(SubscriptionStatus.PAST_DUE, SubscriptionStatus.ACTIVE));
    }

    @Test
    void rejectsIllegalTransitionsFromCanceledAndSameState() {
        assertFalse(stateMachine.canTransition(SubscriptionStatus.CANCELED, SubscriptionStatus.ACTIVE));
        assertFalse(stateMachine.canTransition(SubscriptionStatus.CANCELED, SubscriptionStatus.TRIALING));
        assertFalse(stateMachine.canTransition(SubscriptionStatus.ACTIVE, SubscriptionStatus.TRIALING));
        assertThrows(BadRequestException.class,
                () -> stateMachine.validateTransition(SubscriptionStatus.CANCELED, SubscriptionStatus.ACTIVE));
    }
}
