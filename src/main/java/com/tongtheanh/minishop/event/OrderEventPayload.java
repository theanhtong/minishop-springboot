package com.tongtheanh.minishop.event;

import com.tongtheanh.minishop.order.Order;
import java.util.List;

public record OrderEventPayload(Long orderId, Long userId, long totalAmount, List<Item> items) {

    public record Item(Long productId, int quantity) {
    }

    public static OrderEventPayload from(Order order) {
        return new OrderEventPayload(order.getId(), order.getUser().getId(), order.getTotalAmount(),
                order.getItems().stream()
                        .map(item -> new Item(item.getProduct().getId(), item.getQuantity()))
                        .toList());
    }
}
