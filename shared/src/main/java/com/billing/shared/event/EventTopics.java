package com.billing.shared.event;

/**
 * Shared Kafka topic names across all producers and consumers.
 */
public final class EventTopics {

    private EventTopics() {
    }

    public static final String USAGE_EVENTS = "usage-events";
    public static final String BILLING_EVENTS = "billing-events";
    public static final String PAYMENT_EVENTS = "payment-events";
}
