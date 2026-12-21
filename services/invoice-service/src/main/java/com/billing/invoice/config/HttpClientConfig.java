package com.billing.invoice.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * Configures a client-side load-balanced {@link RestTemplate} so internal
 * service calls (e.g., {@code http://payment-service/...}) resolve dynamically
 * via Eureka + Spring Cloud LoadBalancer.
 */
@Configuration
public class HttpClientConfig {

    @Bean
    @LoadBalanced
    public RestTemplate loadBalancedRestTemplate() {
        return new RestTemplate();
    }
}
