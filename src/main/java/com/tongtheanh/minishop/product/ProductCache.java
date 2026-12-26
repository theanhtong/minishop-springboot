package com.tongtheanh.minishop.product;

import com.tongtheanh.minishop.product.dto.ProductResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ProductCache {

    private static final String KEY_PREFIX = "product:";

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Duration ttl;

    public ProductCache(StringRedisTemplate redis, JsonMapper json,
                        @Value("${app.product-cache-ttl}") Duration ttl) {
        this.redis = redis;
        this.json = json;
        this.ttl = ttl;
    }

    public Optional<ProductResponse> find(Long id) {
        return Optional.ofNullable(redis.opsForValue().get(KEY_PREFIX + id))
                .map(value -> json.readValue(value, ProductResponse.class));
    }

    public void save(ProductResponse product) {
        redis.opsForValue().set(KEY_PREFIX + product.id(), json.writeValueAsString(product), ttl);
    }

    // Before the commit, another request could still read the old row and cache it again.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void evict(ProductChangedEvent event) {
        redis.delete(KEY_PREFIX + event.productId());
    }
}
