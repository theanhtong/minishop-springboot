package com.tongtheanh.minishop.product.dto;

import com.tongtheanh.minishop.product.Product;

public record ProductResponse(Long id, String name, long price, int stock, long soldCount) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getPrice(),
                product.getStock(), product.getSoldCount());
    }
}
