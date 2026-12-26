package com.tongtheanh.minishop.cart;

import com.tongtheanh.minishop.cart.dto.CartItemResponse;
import com.tongtheanh.minishop.cart.dto.CartResponse;
import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

// Each cart is a Redis hash: product id -> quantity.
@Service
public class CartService {

    private static final String KEY_PREFIX = "cart:";

    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hash;
    private final ProductRepository productRepository;
    private final Duration ttl;

    public CartService(StringRedisTemplate redis, ProductRepository productRepository,
                       @Value("${app.cart-ttl}") Duration ttl) {
        this.redis = redis;
        this.hash = redis.opsForHash();
        this.productRepository = productRepository;
        this.ttl = ttl;
    }

    // Names, prices and stock always come from the database, never from the cart.
    public CartResponse getCart(Long userId) {
        Map<Long, Integer> quantities = getQuantities(userId);
        return CartResponse.from(productRepository.findAllById(quantities.keySet()).stream()
                .sorted(Comparator.comparing(Product::getId))
                .map(product -> CartItemResponse.from(product, quantities.get(product.getId())))
                .toList());
    }

    public Map<Long, Integer> getQuantities(Long userId) {
        return hash.entries(key(userId)).entrySet().stream().collect(Collectors.toMap(
                entry -> Long.valueOf(entry.getKey()),
                entry -> Integer.valueOf(entry.getValue())));
    }

    public void setItem(Long userId, Long productId, int quantity) {
        if (!productRepository.existsById(productId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
        hash.put(key(userId), productId.toString(), Integer.toString(quantity));
        redis.expire(key(userId), ttl);
    }

    public void removeItem(Long userId, Long productId) {
        hash.delete(key(userId), productId.toString());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void removeOrderedItems(CartOrderedEvent event) {
        hash.delete(key(event.userId()), event.productIds().stream().map(String::valueOf).toArray());
    }

    private static String key(Long userId) {
        return KEY_PREFIX + userId;
    }
}
