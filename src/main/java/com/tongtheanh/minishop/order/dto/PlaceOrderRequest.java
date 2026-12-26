package com.tongtheanh.minishop.order.dto;

import com.tongtheanh.minishop.order.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public record PlaceOrderRequest(@NotNull PaymentMethod paymentMethod) {
}
