package com.example.inventoryservice.controller;

import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * DISTRIBUTED TRACING — Inventory Service (leaf service, no downstream calls)
 *
 * Demonstrates that:
 *  - traceId is the SAME as in Gateway and Order Service (propagated via B3 headers)
 *  - spanId is UNIQUE to this service (Brave creates a new child span per hop)
 *  - correlationId is the SAME (propagated via X-Correlation-ID header + MDC)
 */
@RestController
@RequestMapping("/inventory")
public class InventoryController {

    private static final Logger log = LoggerFactory.getLogger(InventoryController.class);

    private final Tracer tracer;

    public InventoryController(Tracer tracer) {
        this.tracer = tracer;
    }

    @GetMapping("/{productId}")
    public Map<String, Object> getInventory(@PathVariable String productId) {
        String traceId = currentTraceId();
        String spanId  = currentSpanId();
        String correlationId = MDC.get("correlationId");

        log.info("Inventory Service — traceId={} spanId={} correlationId={} product={}",
                traceId, spanId, correlationId, productId);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("service",       "inventory-service");
        response.put("port",          8082);
        response.put("productId",     productId);
        response.put("stock",         42);
        response.put("warehouse",     "WH-NYC-01");
        response.put("traceId",       traceId);
        response.put("spanId",        spanId);
        response.put("correlationId", correlationId);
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
