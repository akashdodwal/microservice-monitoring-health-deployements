package com.example.monitoring.controller;

import com.example.monitoring.model.Order;
import com.example.monitoring.service.OrderService;
import io.micrometer.core.annotation.Timed;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * TOPIC: MONITORING TOOLS
 *
 * @Timed on a controller method automatically creates a Timer metric named
 * "method.timed" (or the name you specify) with tags for class, method, and
 * exception.  No manual MeterRegistry wiring needed.
 *
 * HTTP server request metrics (http.server.requests) are recorded automatically
 * by Micrometer's Spring MVC integration — no annotation needed for basic timing.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Timed(value = "api.orders.create", description = "Time to create an order")
    public ResponseEntity<Order> createOrder(@RequestBody Map<String, Object> body) {
        String product  = (String) body.get("product");
        int    quantity = (int)    body.get("quantity");
        double price    = ((Number) body.get("price")).doubleValue();

        return ResponseEntity.ok(orderService.createOrder(product, quantity, price));
    }

    @PostMapping("/{id}/process")
    @Timed(value = "api.orders.process", description = "Time to process an order")
    public ResponseEntity<Order> processOrder(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.processOrder(id));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Order> getOrder(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.getOrder(id));
    }

    @GetMapping
    public ResponseEntity<List<Order>> getAllOrders() {
        return ResponseEntity.ok(orderService.getAllOrders());
    }
}
