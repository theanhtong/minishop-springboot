package com.tongtheanh.minishop.cart.dto;

import com.tongtheanh.minishop.product.Product;

public record CartItemResponse(
        Long productId, String name, long price, int quantity, long subtotal, int stock) {

    public static CartItemResponse from(Product product, int quantity) {
        return new CartItemResponse(product.getId(), product.getName(), product.getPrice(),
                quantity, product.getPrice() * quantity, product.getStock());
    }
}
