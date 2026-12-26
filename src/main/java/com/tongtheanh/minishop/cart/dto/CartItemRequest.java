package com.tongtheanh.minishop.cart.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

public record CartItemRequest(@Positive @Max(100) int quantity) {
}
