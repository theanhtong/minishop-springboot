package com.tongtheanh.minishop.cart.dto;

import java.util.List;

public record CartResponse(List<CartItemResponse> items, long totalAmount) {

    public static CartResponse from(List<CartItemResponse> items) {
        return new CartResponse(items, items.stream().mapToLong(CartItemResponse::subtotal).sum());
    }
}
