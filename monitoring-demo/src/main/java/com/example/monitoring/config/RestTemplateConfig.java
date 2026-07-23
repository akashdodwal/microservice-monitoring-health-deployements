package com.example.monitoring.config;

import org.slf4j.MDC;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * TOPIC: DISTRIBUTED TRACING — RestTemplate Configuration
 *
 * Declaring RestTemplate as a @Bean is required for Micrometer Tracing to
 * instrument outgoing HTTP calls. Brave automatically adds B3 headers to
 * every request made with this bean:
 *   X-B3-TraceId      → same traceId propagated to downstream
 *   X-B3-SpanId       → new child spanId for this outgoing call
 *   X-B3-ParentSpanId → this service's spanId
 *
 * The custom interceptor additionally propagates X-Correlation-ID
 * (our business-level identifier) from MDC to every outgoing request.
 */
@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                .additionalInterceptors((request, body, execution) -> {
                    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                    if (correlationId != null) {
                        request.getHeaders().set(CorrelationIdFilter.CORRELATION_HEADER, correlationId);
                    }
                    return execution.execute(request, body);
                })
                .build();
    }
}
