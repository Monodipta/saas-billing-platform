package com.billing.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Single public entry point for the SaaS Billing Platform.
 * Performs reactive JWT validation, Redis blacklist checks, RBAC enforcement,
 * tenant context propagation, correlation ID tagging, and load-balanced routing
 * via Eureka + Spring Cloud LoadBalancer.
 */
@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
