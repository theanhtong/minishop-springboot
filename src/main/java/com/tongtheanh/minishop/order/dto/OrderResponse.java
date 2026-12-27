package com.tongtheanh.minishop.order.dto;

import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.order.OrderStatus;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.order.Recipient;
import com.tongtheanh.minishop.shipment.Shipment;
import com.tongtheanh.minishop.shipment.dto.ShipmentResponse;
import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, OrderStatus status, PaymentMethod paymentMethod, long totalAmount,
                            List<OrderItemResponse> items, Recipient recipient, ShipmentResponse shipment,
                            Instant createdAt, Instant expiresAt) {

    public static OrderResponse from(Order order, Shipment shipment) {
        return new OrderResponse(order.getId(), order.getStatus(), order.getPaymentMethod(),
                order.getTotalAmount(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                order.getRecipient(), shipment == null ? null : ShipmentResponse.from(shipment),
                order.getCreatedAt(), order.getExpiresAt());
    }
}
