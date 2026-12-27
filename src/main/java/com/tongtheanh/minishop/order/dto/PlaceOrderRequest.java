package com.tongtheanh.minishop.order.dto;

import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.order.Recipient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record PlaceOrderRequest(@NotNull PaymentMethod paymentMethod, @NotNull @Valid Recipient recipient) {
}
