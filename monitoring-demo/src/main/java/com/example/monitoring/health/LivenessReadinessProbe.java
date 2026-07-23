package com.example.monitoring.health;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.availability.LivenessStateHealthIndicator;
import org.springframework.boot.actuate.availability.ReadinessStateHealthIndicator;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * TOPIC: HEALTH CHECKS (Kubernetes Probes)
 *
 * Liveness  → /actuator/health/liveness
 *   Kubernetes restarts the pod if this returns DOWN.
 *   Signals: "Is the process alive and not deadlocked?"
 *
 * Readiness → /actuator/health/readiness
 *   Kubernetes removes the pod from load-balancer rotation if DOWN.
 *   Signals: "Is the app ready to accept traffic?"
 *
 * Call setReadinessAccepting(false) during graceful shutdown or startup.
 * Call setLivenessBroken() if the app detects an unrecoverable state.
 */
@Component
public class LivenessReadinessProbe {

    private static final Logger log = LoggerFactory.getLogger(LivenessReadinessProbe.class);

    private final ApplicationEventPublisher eventPublisher;
    private final ApplicationAvailability availability;

    public LivenessReadinessProbe(ApplicationEventPublisher eventPublisher,
                                  ApplicationAvailability availability) {
        this.eventPublisher = eventPublisher;
        this.availability = availability;
    }

    /** Call this when the app finishes loading (e.g. after warm-up). */
    public void setReadinessAccepting() {
        log.info("Setting readiness state: ACCEPTING_TRAFFIC");
        AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.ACCEPTING_TRAFFIC);
    }

    /** Call during graceful shutdown so k8s stops routing traffic before the pod stops. */
    public void setReadinessRefusing() {
        log.info("Setting readiness state: REFUSING_TRAFFIC");
        AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.REFUSING_TRAFFIC);
    }

    /** Call when the application detects an unrecoverable error; k8s will restart. */
    public void setLivenessBroken() {
        log.error("Setting liveness state: BROKEN — pod will be restarted by Kubernetes");
        AvailabilityChangeEvent.publish(eventPublisher, this, LivenessState.BROKEN);
    }

    public ReadinessState currentReadiness() {
        return availability.getState(ReadinessState.class);
    }

    public LivenessState currentLiveness() {
        return availability.getState(LivenessState.class);
    }
}
