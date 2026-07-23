package com.example.monitoring.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * TOPIC: MONITORING TOOLS
 *
 * Quick reference endpoint listing all Actuator endpoints used in the demo.
 * GET /demo/actuator-guide
 */
@RestController
@RequestMapping("/demo")
public class ActuatorDemoController {

    @GetMapping("/actuator-guide")
    public ResponseEntity<Map<String, Object>> actuatorGuide() {
        Map<String, Object> guide = new LinkedHashMap<>();

        Map<String, String> healthEndpoints = new LinkedHashMap<>();
        healthEndpoints.put("/actuator/health",            "Overall health rollup (UP/DOWN)");
        healthEndpoints.put("/actuator/health/database",   "Custom DB health indicator");
        healthEndpoints.put("/actuator/health/externalApi","External service health check");
        healthEndpoints.put("/actuator/health/diskSpace",  "Custom disk-space check");
        healthEndpoints.put("/actuator/health/liveness",   "Kubernetes liveness probe");
        healthEndpoints.put("/actuator/health/readiness",  "Kubernetes readiness probe");

        Map<String, String> metricsEndpoints = new LinkedHashMap<>();
        metricsEndpoints.put("/actuator/prometheus", "Prometheus scrape endpoint (all Micrometer metrics)");
        metricsEndpoints.put("/actuator/metrics",    "List of all metric names");
        metricsEndpoints.put("/actuator/metrics/orders.created.total",    "Custom counter: orders created");
        metricsEndpoints.put("/actuator/metrics/orders.processing.duration", "Custom timer: processing time");
        metricsEndpoints.put("/actuator/metrics/orders.pending.count",    "Custom gauge: pending orders");
        metricsEndpoints.put("/actuator/metrics/http.server.requests",    "Auto: HTTP request metrics");
        metricsEndpoints.put("/actuator/metrics/jvm.memory.used",         "Auto: JVM memory");

        Map<String, String> otherEndpoints = new LinkedHashMap<>();
        otherEndpoints.put("/actuator/info",      "App info (version, build)");
        otherEndpoints.put("/actuator/env",       "Environment properties");
        otherEndpoints.put("/actuator/beans",     "All Spring beans");
        otherEndpoints.put("/actuator/loggers",   "Logger levels (changeable at runtime via POST)");
        otherEndpoints.put("/actuator/threaddump","JVM thread dump");
        otherEndpoints.put("/actuator/heapdump", "JVM heap dump (binary download)");

        guide.put("healthEndpoints", healthEndpoints);
        guide.put("metricsEndpoints", metricsEndpoints);
        guide.put("otherEndpoints", otherEndpoints);
        guide.put("prometheusUI", "http://localhost:9090");
        guide.put("grafanaUI",    "http://localhost:3000  (admin/admin)");

        return ResponseEntity.ok(guide);
    }
}
