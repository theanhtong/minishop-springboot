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
import java.util.Comparator;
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
    public OrderResponse placeOrder(Long userId, UUID idempotencyKey, PaymentMethod paymentMethod) {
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
        // Cash is paid on delivery, so those orders never expire.
        Instant expiresAt = paymentMethod == PaymentMethod.COD ? null : Instant.now().plus(orderTtl);
        Order order = new Order(user, idempotencyKey, paymentMethod, expiresAt);
        quantities.forEach((productId, quantity) ->
                order.addItem(productService.takeStock(productId, quantity), quantity));
        orderRepository.save(order);
        outboxService.save(order, EventType.ORDER_CREATED);

        events.publishEvent(new CartOrderedEvent(userId, quantities.keySet()));
        return OrderResponse.from(order);
    }

    @Transactional
    public boolean cancelIfUnpaid(Long orderId) {
        Order order = findForUpdate(orderId);
        if (!order.isPending()) {
            return false;
        }
        cancel(order);
        return true;
    }

    @Transactional
    public OrderResponse cancelCodOrder(Long orderId) {
        Order order = findForUpdate(orderId);
        if (!order.isPending() || order.getPaymentMethod() != PaymentMethod.COD) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending COD orders can be cancelled");
        }
        cancel(order);
        return OrderResponse.from(order);
    }

    private void cancel(Order order) {
        order.cancel();
        order.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .forEach(item -> productService.addStock(item.getProduct().getId(), item.getQuantity()));
    }

    private Order findForUpdate(Long orderId) {
        return orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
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
