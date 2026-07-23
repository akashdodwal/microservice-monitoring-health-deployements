package com.example.monitoring.metrics;

import com.example.monitoring.repository.OrderRepository;
import io.micrometer.core.instrument.*;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * TOPIC: MONITORING TOOLS
 *
 * Demonstrates the three core Micrometer metric types:
 *   Counter  – monotonically increasing count (orders created, errors)
 *   Timer    – measures duration and throughput
 *   Gauge    – snapshot of a current value (active orders in queue)
 *
 * These metrics are scraped by Prometheus at /actuator/prometheus
 * and visualised in Grafana dashboards.
 */
@Service
public class OrderMetricsService {

    private static final Logger log = LoggerFactory.getLogger(OrderMetricsService.class);

    // --- 1. COUNTER: total orders placed, broken down by status -------
    private final Counter ordersCreatedCounter;
    private final Counter ordersCompletedCounter;
    private final Counter ordersFailedCounter;

    // --- 2. TIMER: how long order processing takes --------------------
    private final Timer orderProcessingTimer;

    // --- 3. GAUGE: live count of orders currently being processed -----
    private final AtomicInteger activeOrdersGauge = new AtomicInteger(0);

    private final MeterRegistry meterRegistry;
    private final OrderRepository orderRepository;

    public OrderMetricsService(MeterRegistry meterRegistry, OrderRepository orderRepository) {
        this.meterRegistry = meterRegistry;
        this.orderRepository = orderRepository;

        // Counter — each call to .increment() adds 1
        this.ordersCreatedCounter = Counter.builder("orders.created.total")
                .description("Total number of orders created")
                .tag("app", "monitoring-demo")
                .register(meterRegistry);

        this.ordersCompletedCounter = Counter.builder("orders.completed.total")
                .description("Total number of orders completed successfully")
                .tag("app", "monitoring-demo")
                .register(meterRegistry);

        this.ordersFailedCounter = Counter.builder("orders.failed.total")
                .description("Total number of orders that failed")
                .tag("app", "monitoring-demo")
                .register(meterRegistry);

        // Timer — wraps a block of code and records its duration
        this.orderProcessingTimer = Timer.builder("orders.processing.duration")
                .description("Time taken to process an order")
                .tag("app", "monitoring-demo")
                .register(meterRegistry);
    }

    // Gauge backed by the DB — registers once after the repository is ready
    @PostConstruct
    public void registerDbGauge() {
        Gauge.builder("orders.pending.count", orderRepository,
                        repo -> repo.countByStatus(com.example.monitoring.model.Order.OrderStatus.PENDING))
                .description("Number of orders currently in PENDING state")
                .tag("app", "monitoring-demo")
                .register(meterRegistry);

        // In-memory gauge for active processing count
        Gauge.builder("orders.active.count", activeOrdersGauge, AtomicInteger::get)
                .description("Number of orders currently being processed (in memory)")
                .tag("app", "monitoring-demo")
                .register(meterRegistry);
    }

    // ---- Public helpers called by OrderService ----------------------

    public void recordOrderCreated() {
        ordersCreatedCounter.increment();
        log.info("Metric: orders.created.total incremented");
    }

    public void recordOrderCompleted() {
        ordersCompletedCounter.increment();
        activeOrdersGauge.decrementAndGet();
        log.info("Metric: orders.completed.total incremented");
    }

    public void recordOrderFailed() {
        ordersFailedCounter.increment();
        activeOrdersGauge.decrementAndGet();
        log.warn("Metric: orders.failed.total incremented");
    }

    public void incrementActiveOrders() {
        activeOrdersGauge.incrementAndGet();
    }

    /**
     * Wraps a Runnable with the Timer so duration is recorded automatically.
     * Usage: metricsService.timeOrderProcessing(() -> doWork());
     */
    public void timeOrderProcessing(Runnable task) {
        orderProcessingTimer.record(task);
    }
}
