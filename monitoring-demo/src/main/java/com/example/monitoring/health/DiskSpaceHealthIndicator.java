package com.example.monitoring.health;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.io.File;

/**
 * TOPIC: HEALTH CHECKS
 *
 * Custom disk-space check with a configurable threshold.
 * Spring Boot's built-in DiskSpaceHealthIndicator exists, but this shows
 * how to write your own with custom logic and business-specific thresholds.
 *
 * Endpoint: GET /actuator/health/diskSpace
 */
@Component("diskSpaceHealthIndicator")  // overrides Spring Boot's auto-configured bean; health path stays /actuator/health/diskSpace
public class DiskSpaceHealthIndicator implements HealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(DiskSpaceHealthIndicator.class);

    private static final long WARNING_THRESHOLD_BYTES = 500L * 1024 * 1024;  // 500 MB
    private static final long CRITICAL_THRESHOLD_BYTES = 100L * 1024 * 1024; // 100 MB

    @Override
    public Health health() {
        File root = new File("/");
        long freeBytes = root.getFreeSpace();
        long totalBytes = root.getTotalSpace();
        long usedBytes = totalBytes - freeBytes;
        double usedPercent = totalBytes > 0 ? (double) usedBytes / totalBytes * 100 : 0;

        Health.Builder builder;

        if (freeBytes < CRITICAL_THRESHOLD_BYTES) {
            log.error("CRITICAL: Disk space critically low — {} MB free", freeBytes / (1024 * 1024));
            builder = Health.down().withDetail("status", "CRITICAL - disk almost full");
        } else if (freeBytes < WARNING_THRESHOLD_BYTES) {
            log.warn("WARNING: Disk space low — {} MB free", freeBytes / (1024 * 1024));
            // Use 'unknown' to indicate a warning state (not fully up, not down)
            builder = Health.unknown().withDetail("status", "WARNING - disk space low");
        } else {
            builder = Health.up().withDetail("status", "Disk space OK");
        }

        return builder
                .withDetail("freeSpaceMB", freeBytes / (1024 * 1024))
                .withDetail("totalSpaceMB", totalBytes / (1024 * 1024))
                .withDetail("usedPercent", String.format("%.1f%%", usedPercent))
                .build();
    }
}
