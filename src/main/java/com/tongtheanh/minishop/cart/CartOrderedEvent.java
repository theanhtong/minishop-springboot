package com.tongtheanh.minishop.cart;

import java.util.Set;

public record CartOrderedEvent(Long userId, Set<Long> productIds) {
}
