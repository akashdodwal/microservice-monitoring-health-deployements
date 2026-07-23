package com.example.monitoring.health;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * TOPIC: HEALTH CHECKS
 *
 * Simulates a health check for an upstream / external service dependency.
 * Uses https://httpbin.org/status/200 as a live external endpoint.
 *
 * In real projects this would be your payment gateway, auth service, etc.
 *
 * Endpoint: GET /actuator/health/externalApi
 */
@Component("externalApi")
public class ExternalApiHealthIndicator implements HealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(ExternalApiHealthIndicator.class);

    private static final String EXTERNAL_URL = "https://httpbin.org/status/200";
    private static final int TIMEOUT_MS = 3000;

    @Override
    public Health health() {
        long start = System.currentTimeMillis();
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(EXTERNAL_URL).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestMethod("GET");

            int responseCode = connection.getResponseCode();
            long responseTime = System.currentTimeMillis() - start;

            if (responseCode == 200) {
                return Health.up()
                        .withDetail("url", EXTERNAL_URL)
                        .withDetail("httpStatus", responseCode)
                        .withDetail("responseTimeMs", responseTime)
                        .build();
            } else {
                return Health.down()
                        .withDetail("url", EXTERNAL_URL)
                        .withDetail("httpStatus", responseCode)
                        .withDetail("responseTimeMs", responseTime)
                        .build();
            }

        } catch (Exception e) {
            log.warn("External API health check failed: {}", e.getMessage());
            return Health.down()
                    .withDetail("url", EXTERNAL_URL)
                    .withDetail("error", e.getMessage())
                    .withDetail("responseTimeMs", System.currentTimeMillis() - start)
                    .build();
        }
    }
}
