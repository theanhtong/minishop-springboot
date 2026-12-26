package com.tongtheanh.minishop.order.dto;

import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.order.OrderStatus;
import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, OrderStatus status, long totalAmount, List<OrderItemResponse> items,
                            Instant createdAt, Instant expiresAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getStatus(), order.getTotalAmount(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                order.getCreatedAt(), order.getExpiresAt());
    }
}
