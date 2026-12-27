package com.tongtheanh.minishop.support;

import com.tongtheanh.minishop.auth.TokenService;
import com.tongtheanh.minishop.order.Recipient;
import com.tongtheanh.minishop.user.User;
import com.tongtheanh.minishop.user.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "app.jwt.secret=dGVzdC1vbmx5LXNlY3JldC1rZXktMzItYnl0ZXMhISE=",
        "app.admin.email=admin@example.com",
        "app.admin.password=admin-secret",
        "app.payment.provider=simulator",
        "app.payment.webhook-secret=test-webhook-secret",
        // Tests call the jobs themselves.
        "app.order-expiry-interval=1h",
        "app.shipment-simulator.enabled=false",
        "app.outbox-interval=1h",
        // Only EventTests start Kafka.
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
@Import(ContainersTestConfig.class)
public abstract class IntegrationTest {

    protected static final Recipient RECIPIENT = new Recipient("Test User", "0901234567", "1 Test Street, Ha Noi");

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected StringRedisTemplate redis;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TokenService tokenService;

    // Every test creates its own users, so tests do not affect each other.
    protected User newCustomer() {
        String email = "customer_" + COUNTER.incrementAndGet() + "@example.com";
        return userRepository.save(new User(email, "not-a-real-hash", "Test User"));
    }

    protected User admin() {
        return userRepository.findByEmail("admin@example.com").orElseThrow();
    }

    protected String bearer(User user) {
        return "Bearer " + tokenService.createAccessToken(user);
    }

    // Runs all tasks at the same moment and returns the errors they threw.
    protected List<Throwable> runTogether(List<Callable<?>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Throwable> errors = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(20)) {
            List<Future<?>> futures = new ArrayList<>();
            for (Callable<?> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                try {
                    future.get(60, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    errors.add(e.getCause());
                }
            }
        }
        return errors;
    }
}
