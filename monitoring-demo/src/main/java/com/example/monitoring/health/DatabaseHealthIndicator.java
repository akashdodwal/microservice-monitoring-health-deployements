package com.example.monitoring.health;

import com.example.monitoring.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * TOPIC: HEALTH CHECKS
 *
 * Custom HealthIndicator that verifies the database is reachable
 * and reports useful details (record counts, status breakdown).
 *
 * Endpoint: GET /actuator/health/database
 * Also rolled up into: GET /actuator/health
 */
@Component("database")          // name shown in /actuator/health JSON
public class DatabaseHealthIndicator implements HealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(DatabaseHealthIndicator.class);

    private final OrderRepository orderRepository;

    public DatabaseHealthIndicator(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Override
    public Health health() {
        try {
            long totalOrders = orderRepository.count();
            long pendingOrders = orderRepository.countByStatus(
                    com.example.monitoring.model.Order.OrderStatus.PENDING);
            long failedOrders = orderRepository.countByStatus(
                    com.example.monitoring.model.Order.OrderStatus.FAILED);

            // Alert if too many failed orders (business-level health rule)
            if (failedOrders > 100) {
                return Health.down()
                        .withDetail("reason", "Too many failed orders: " + failedOrders)
                        .withDetail("totalOrders", totalOrders)
                        .withDetail("failedOrders", failedOrders)
                        .build();
            }

            return Health.up()
                    .withDetail("status", "Database is reachable")
                    .withDetail("totalOrders", totalOrders)
                    .withDetail("pendingOrders", pendingOrders)
                    .withDetail("failedOrders", failedOrders)
                    .build();

        } catch (Exception e) {
            log.error("Database health check failed", e);
            return Health.down()
                    .withDetail("error", e.getMessage())
                    .withException(e)
                    .build();
        }
    }
}
