package com.example.monitoring.controller;

import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * TOPIC: DISTRIBUTED TRACING
 *
 * Demonstrates the three distributed tracing identifiers in action:
 *
 *   traceId       — set by Micrometer/Brave at the entry point; SAME across all services
 *   spanId        — set by Micrometer/Brave per service hop; DIFFERENT per service
 *   correlationId — set by CorrelationIdFilter (our code); SAME across all services
 *
 * GET /demo/tracing/trace
 *   → logs traceId/spanId/correlationId here (monitoring-demo)
 *   → calls inventory-service (port 8082) via RestTemplate
 *   → Brave auto-propagates B3 headers to inventory-service
 *   → inventory-service gets the SAME traceId, a NEW spanId
 *   → returns both sets of IDs side by side so the difference is obvious
 *
 * View the full trace in Zipkin: http://localhost:9411
 */
@RestController
@RequestMapping("/demo/tracing")
public class TracingDemoController {

    private static final Logger log = LoggerFactory.getLogger(TracingDemoController.class);

    private final RestTemplate restTemplate;
    private final Tracer tracer;

    @Value("${services.inventory-url:http://localhost:8082}")
    private String inventoryServiceUrl;

    public TracingDemoController(RestTemplate restTemplate, Tracer tracer) {
        this.restTemplate = restTemplate;
        this.tracer = tracer;
    }

    @GetMapping("/trace")
    @SuppressWarnings("unchecked")
    public Map<String, Object> traceDemo() {
        String traceId       = currentTraceId();
        String spanId        = currentSpanId();
        String correlationId = MDC.get("correlationId");

        log.info("monitoring-demo — traceId={} spanId={} correlationId={}",
                traceId, spanId, correlationId);

        // Call inventory-service — Brave propagates B3 headers automatically
        Map<String, Object> inventoryResponse = null;
        String downstreamError = null;
        try {
            inventoryResponse = restTemplate.getForObject(
                    inventoryServiceUrl + "/inventory/LAPTOP-001", Map.class);
        } catch (Exception e) {
            downstreamError = "inventory-service not reachable: " + e.getMessage();
            log.warn("Could not reach inventory-service: {}", e.getMessage());
        }

        Map<String, Object> explanation = new LinkedHashMap<>();
        explanation.put("traceId",       "SAME across all services — identifies the full request chain");
        explanation.put("spanId",        "DIFFERENT per service — identifies each individual hop");
        explanation.put("correlationId", "SAME across all services — your custom business header");

        Map<String, Object> thisService = new LinkedHashMap<>();
        thisService.put("service",       "monitoring-demo");
        thisService.put("port",          8080);
        thisService.put("spanId",        spanId);
        thisService.put("correlationId", correlationId);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("explanation",     explanation);
        response.put("traceId",         traceId);
        response.put("monitoring-demo", thisService);

        if (inventoryResponse != null) {
            response.put("inventory-service", inventoryResponse);
        } else {
            response.put("inventory-service", downstreamError);
        }
        response.put("zipkinUI", "http://localhost:9411 — search by traceId above");
        return response;
    }

    private String currentTraceId() {
        var span = tracer.currentSpan();
        return span != null ? span.context().traceId() : "no-trace";
    }

    private String currentSpanId() {
        var span = tracer.currentSpan();
        return span != null ? span.context().spanId() : "no-span";
    }
}
