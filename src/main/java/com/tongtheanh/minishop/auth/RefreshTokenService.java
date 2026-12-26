package com.tongtheanh.minishop.auth;

import com.tongtheanh.minishop.common.SecretToken;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class RefreshTokenService {

    private static final String KEY_PREFIX = "refresh_token:";

    private final StringRedisTemplate redis;
    private final Duration ttl;

    public RefreshTokenService(StringRedisTemplate redis,
                               @Value("${app.refresh-token-ttl}") Duration ttl) {
        this.redis = redis;
        this.ttl = ttl;
    }

    public String create(Long userId) {
        String token = SecretToken.generate();
        redis.opsForValue().set(key(token), userId.toString(), ttl);
        return token;
    }

    public Optional<Long> findUserId(String token) {
        return Optional.ofNullable(redis.opsForValue().get(key(token))).map(Long::valueOf);
    }

    public void delete(String token) {
        redis.delete(key(token));
    }

    private static String key(String token) {
        return KEY_PREFIX + SecretToken.hash(token);
    }
}
