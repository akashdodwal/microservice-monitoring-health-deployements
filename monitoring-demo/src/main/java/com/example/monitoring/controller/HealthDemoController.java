package com.example.monitoring.controller;

import com.example.monitoring.health.LivenessReadinessProbe;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * TOPIC: HEALTH CHECKS
 *
 * Exposes demo endpoints to manually trigger readiness/liveness state changes.
 * Useful to show what happens in Kubernetes when probes fail.
 *
 * POST /demo/health/refuse   → sets REFUSING_TRAFFIC (k8s stops routing here)
 * POST /demo/health/accept   → sets ACCEPTING_TRAFFIC
 * POST /demo/health/break    → sets BROKEN liveness (k8s will restart pod)
 * GET  /demo/health/state    → returns current probe states
 */
@RestController
@RequestMapping("/demo/health")
public class HealthDemoController {

    private final LivenessReadinessProbe probe;

    public HealthDemoController(LivenessReadinessProbe probe) {
        this.probe = probe;
    }

    @PostMapping("/refuse")
    public ResponseEntity<Map<String, String>> refuseTraffic() {
        probe.setReadinessRefusing();
        return ResponseEntity.ok(Map.of(
                "action", "Readiness set to REFUSING_TRAFFIC",
                "effect", "Kubernetes will remove this pod from load-balancer"
        ));
    }

    @PostMapping("/accept")
    public ResponseEntity<Map<String, String>> acceptTraffic() {
        probe.setReadinessAccepting();
        return ResponseEntity.ok(Map.of(
                "action", "Readiness set to ACCEPTING_TRAFFIC",
                "effect", "Kubernetes will route traffic to this pod"
        ));
    }

    @PostMapping("/break")
    public ResponseEntity<Map<String, String>> breakLiveness() {
        probe.setLivenessBroken();
        return ResponseEntity.ok(Map.of(
                "action", "Liveness set to BROKEN",
                "effect", "Kubernetes will restart this pod"
        ));
    }

    @GetMapping("/state")
    public ResponseEntity<Map<String, String>> probeState() {
        ReadinessState readiness = probe.currentReadiness();
        LivenessState liveness   = probe.currentLiveness();
        return ResponseEntity.ok(Map.of(
                "liveness",  liveness  != null ? liveness.name()  : "UNKNOWN",
                "readiness", readiness != null ? readiness.name() : "UNKNOWN",
                "livenessEndpoint",  "/actuator/health/liveness",
                "readinessEndpoint", "/actuator/health/readiness"
        ));
    }
}
