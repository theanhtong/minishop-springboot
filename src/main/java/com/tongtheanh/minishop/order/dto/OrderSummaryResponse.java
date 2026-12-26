package com.tongtheanh.minishop.order.dto;

import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.order.OrderStatus;
import java.time.Instant;

public record OrderSummaryResponse(Long id, OrderStatus status, long totalAmount,
                                   Instant createdAt, Instant expiresAt) {

    public static OrderSummaryResponse from(Order order) {
        return new OrderSummaryResponse(order.getId(), order.getStatus(), order.getTotalAmount(),
                order.getCreatedAt(), order.getExpiresAt());
    }
}
