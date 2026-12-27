package com.tongtheanh.minishop.product.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

// Positive adds stock, negative removes it.
public record AdjustStockRequest(@Min(-1_000_000) @Max(1_000_000) int quantity) {
}
