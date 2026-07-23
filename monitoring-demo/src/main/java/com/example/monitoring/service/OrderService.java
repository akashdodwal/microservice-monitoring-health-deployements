package com.example.monitoring.service;

import com.example.monitoring.metrics.OrderMetricsService;
import com.example.monitoring.model.Order;
import com.example.monitoring.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OrderMetricsService metricsService;

    public OrderService(OrderRepository orderRepository, OrderMetricsService metricsService) {
        this.orderRepository = orderRepository;
        this.metricsService = metricsService;
    }

    public Order createOrder(String product, int quantity, double price) {
        Order order = Order.builder()
                .product(product)
                .quantity(quantity)
                .price(price)
                .status(Order.OrderStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();

        Order saved = orderRepository.save(order);
        metricsService.recordOrderCreated();
        log.info("Created order #{} for product '{}'", saved.getId(), product);
        return saved;
    }

    /** Simulates processing with a random delay — Timer metric captures this duration. */
    public Order processOrder(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));

        metricsService.incrementActiveOrders();
        order.setStatus(Order.OrderStatus.PROCESSING);
        orderRepository.save(order);

        metricsService.timeOrderProcessing(() -> {
            try {
                // Simulate variable processing time (50–300 ms)
                Thread.sleep(ThreadLocalRandom.current().nextLong(50, 300));

                // Simulate 10% failure rate for demo purposes
                if (ThreadLocalRandom.current().nextInt(10) == 0) {
                    throw new RuntimeException("Simulated processing failure");
                }

                order.setStatus(Order.OrderStatus.COMPLETED);
                orderRepository.save(order);
                metricsService.recordOrderCompleted();
                log.info("Order #{} completed", orderId);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                order.setStatus(Order.OrderStatus.FAILED);
                orderRepository.save(order);
                metricsService.recordOrderFailed();
                log.error("Order #{} failed: {}", orderId, e.getMessage());
            }
        });

        return orderRepository.findById(orderId).orElse(order);
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    public Order getOrder(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found: " + id));
    }
}
