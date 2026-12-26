package com.tongtheanh.minishop.order;

import com.tongtheanh.minishop.cart.CartOrderedEvent;
import com.tongtheanh.minishop.cart.CartService;
import com.tongtheanh.minishop.common.PageResponse;
import com.tongtheanh.minishop.event.EventType;
import com.tongtheanh.minishop.event.OutboxService;
import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.order.dto.OrderSummaryResponse;
import com.tongtheanh.minishop.product.ProductService;
import com.tongtheanh.minishop.user.User;
import com.tongtheanh.minishop.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductService productService;
    private final CartService cartService;
    private final OutboxService outboxService;
    private final ApplicationEventPublisher events;
    private final Duration orderTtl;
    private final int maxPendingOrders;

    public OrderService(OrderRepository orderRepository, UserRepository userRepository,
                        ProductService productService, CartService cartService, OutboxService outboxService,
                        ApplicationEventPublisher events, @Value("${app.order-ttl}") Duration orderTtl,
                        @Value("${app.max-pending-orders}") int maxPendingOrders) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.productService = productService;
        this.cartService = cartService;
        this.outboxService = outboxService;
        this.events = events;
        this.orderTtl = orderTtl;
        this.maxPendingOrders = maxPendingOrders;
    }

    @Transactional
    public OrderResponse placeOrder(Long userId, UUID idempotencyKey) {
        // Orders of the same user run one after another, so the two checks below are safe.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        Optional<Order> existing = orderRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return OrderResponse.from(existing.get());
        }
        if (orderRepository.countByUserIdAndStatus(userId, OrderStatus.PENDING) >= maxPendingOrders) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have " + maxPendingOrders + " unpaid orders");
        }

        // Always lock products in ascending id order, so two orders cannot deadlock.
        Map<Long, Integer> quantities = new TreeMap<>(cartService.getQuantities(userId));
        if (quantities.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your cart is empty");
        }
        Order order = new Order(user, idempotencyKey, Instant.now().plus(orderTtl));
        quantities.forEach((productId, quantity) ->
                order.addItem(productService.takeStock(productId, quantity), quantity));
        orderRepository.save(order);
        outboxService.save(order, EventType.ORDER_CREATED);

        events.publishEvent(new CartOrderedEvent(userId, quantities.keySet()));
        return OrderResponse.from(order);
    }

    public PageResponse<OrderSummaryResponse> getOrders(Long userId, int page, int size) {
        return PageResponse.from(orderRepository
                .findByUserId(userId, PageRequest.of(page, size, Sort.by("id").descending()))
                .map(OrderSummaryResponse::from));
    }

    public OrderResponse getOrder(Long userId, Long orderId) {
        return orderRepository.findByIdAndUserId(orderId, userId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }
}
