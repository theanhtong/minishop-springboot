package com.tongtheanh.minishop.product.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

public record AddStockRequest(@Positive @Max(1_000_000) int quantity) {
}
