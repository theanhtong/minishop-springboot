package com.tongtheanh.minishop.order;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpiryJob {

    private static final Limit BATCH_SIZE = Limit.of(100);

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    // Each order has its own transaction, so one failure does not stop the others.
    @Scheduled(initialDelayString = "${app.order-expiry-interval}", fixedDelayString = "${app.order-expiry-interval}")
    public void cancelExpiredOrders() {
        for (Long orderId : orderRepository.findExpiredIds(Instant.now(), BATCH_SIZE)) {
            try {
                if (orderService.cancelIfUnpaid(orderId)) {
                    log.info("Order {} expired", orderId);
                }
            } catch (RuntimeException e) {
                log.error("Could not cancel order {}", orderId, e);
            }
        }
    }
}
