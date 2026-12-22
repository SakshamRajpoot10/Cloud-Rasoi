package com.palais.controller;

import com.palais.entity.Order;
import com.palais.entity.OrderItem;
import com.palais.exception.ResourceNotFoundException;
import com.palais.identity.JwtAuthFilter;
import com.palais.repository.OrderItemRepository;
import com.palais.repository.OrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Legacy /api/orders endpoint locked down for v2 parity safety.
 * Automatic 8-second delivery threads and client-supplied prices have been removed.
 * Use /api/v1/quotes and /api/v1/orders for all new checkouts.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public OrderController(OrderRepository orderRepository, OrderItemRepository orderItemRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> placeOrderDeprecated() {
        throw new ResponseStatusException(
                HttpStatus.GONE,
                "Legacy checkout is disabled for security. Please use /api/v1/quotes and /api/v1/orders."
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getOrderById(
            @PathVariable Long id,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        if (order.getUserId() == null || !order.getUserId().equals(principal.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied.");
        }
        List<OrderItem> items = orderItemRepository.findByOrderId(id);
        return ResponseEntity.ok(Map.of("order", order, "items", items));
    }

    @GetMapping("/user/{userId}")
    public List<Order> getOrdersByUserId(
            @PathVariable Long userId,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        if (!principal.userId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied.");
        }
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> updateOrderStatusDeprecated() {
        throw new ResponseStatusException(
                HttpStatus.GONE,
                "Direct status mutation is disabled. Use /api/v1/orders/{id}/transitions."
        );
    }
}
