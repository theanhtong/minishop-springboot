package com.tongtheanh.minishop.order.dto;

import com.tongtheanh.minishop.order.OrderItem;

public record OrderItemResponse(Long productId, String name, long unitPrice, int quantity, long subtotal) {

    public static OrderItemResponse from(OrderItem item) {
        return new OrderItemResponse(item.getProduct().getId(), item.getProduct().getName(),
                item.getUnitPrice(), item.getQuantity(), item.getSubtotal());
    }
}
