package com.tongtheanh.minishop.order;

import com.tongtheanh.minishop.cart.CartOrderedEvent;
import com.tongtheanh.minishop.cart.CartService;
import com.tongtheanh.minishop.common.PageResponse;
import com.tongtheanh.minishop.event.EventType;
import com.tongtheanh.minishop.event.OutboxService;
import com.tongtheanh.minishop.order.dto.AdminOrderResponse;
import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.order.dto.OrderSummaryResponse;
import com.tongtheanh.minishop.payment.PaymentService;
import com.tongtheanh.minishop.product.ProductService;
import com.tongtheanh.minishop.shipment.Shipment;
import com.tongtheanh.minishop.shipment.ShipmentRepository;
import com.tongtheanh.minishop.shipment.ShipmentStatus;
import com.tongtheanh.minishop.user.User;
import com.tongtheanh.minishop.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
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
    private final PaymentService paymentService;
    private final ShipmentRepository shipmentRepository;
    private final ApplicationEventPublisher events;
    private final Duration orderTtl;
    private final int maxPendingOrders;

    public OrderService(OrderRepository orderRepository, UserRepository userRepository,
                        ProductService productService, CartService cartService, OutboxService outboxService,
                        PaymentService paymentService, ShipmentRepository shipmentRepository,
                        ApplicationEventPublisher events, @Value("${app.order-ttl}") Duration orderTtl,
                        @Value("${app.max-pending-orders}") int maxPendingOrders) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.productService = productService;
        this.cartService = cartService;
        this.outboxService = outboxService;
        this.paymentService = paymentService;
        this.shipmentRepository = shipmentRepository;
        this.events = events;
        this.orderTtl = orderTtl;
        this.maxPendingOrders = maxPendingOrders;
    }

    @Transactional
    public OrderResponse placeOrder(Long userId, UUID idempotencyKey, PaymentMethod paymentMethod,
                                    Recipient recipient) {
        // Orders of the same user run one after another, so the two checks below are safe.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        Optional<Order> existing = orderRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return OrderResponse.from(existing.get(), findShipment(existing.get()));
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
        Order order = new Order(user, idempotencyKey, paymentMethod, recipient, expiresAt);
        quantities.forEach((productId, quantity) ->
                order.addItem(productService.takeStock(productId, quantity), quantity));
        orderRepository.save(order);
        Shipment shipment = paymentMethod == PaymentMethod.COD
                ? shipmentRepository.save(new Shipment(order)) : null;
        outboxService.save(order, EventType.ORDER_CREATED);

        events.publishEvent(new CartOrderedEvent(userId, quantities.keySet()));
        return OrderResponse.from(order, shipment);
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
    public OrderResponse cancelMyOrder(Long userId, Long orderId) {
        Order order = findForUpdate(orderId);
        if (!order.getUser().getId().equals(userId)) {
            throw notFound();
        }
        return cancel(order);
    }

    @Transactional
    public OrderResponse cancelOrder(Long orderId) {
        return cancel(findForUpdate(orderId));
    }

    // The goods have not left yet, so all the stock comes back at once.
    private OrderResponse cancel(Order order) {
        Shipment shipment = findShipment(order);
        boolean notShipped = shipment == null || shipment.getStatus() == ShipmentStatus.PREPARING;
        if (order.getStatus() == OrderStatus.CANCELLED || !notShipped) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order can no longer be cancelled");
        }
        order.cancel();
        if (shipment != null) {
            shipment.cancel();
        }
        paymentService.markForRefund(order);
        order.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .forEach(item -> productService.adjustStock(item.getProduct().getId(), item.getQuantity()));
        return OrderResponse.from(order, shipment);
    }

    private Order findForUpdate(Long orderId) {
        return orderRepository.findByIdForUpdate(orderId).orElseThrow(OrderService::notFound);
    }

    // Null while a bank transfer order is not paid.
    private Shipment findShipment(Order order) {
        return shipmentRepository.findByOrderId(order.getId()).orElse(null);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
    }

    public PageResponse<OrderSummaryResponse> getOrders(Long userId, int page, int size) {
        return PageResponse.from(orderRepository
                .findByUserId(userId, PageRequest.of(page, size, Sort.by("id").descending()))
                .map(OrderSummaryResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminOrderResponse> getAllOrders(int page, int size) {
        Page<Order> orders = orderRepository.findAll(PageRequest.of(page, size, Sort.by("id").descending()));
        List<Long> ids = orders.map(Order::getId).toList();
        // Loads the items and users of the whole page at once, not one query per order.
        orderRepository.findWithItemsByIdIn(ids);
        Map<Long, Shipment> shipments = shipmentRepository.findByOrderIdIn(ids).stream()
                .collect(Collectors.toMap(shipment -> shipment.getOrder().getId(), Function.identity()));
        return PageResponse.from(orders.map(order -> new AdminOrderResponse(order.getUser().getEmail(),
                OrderResponse.from(order, shipments.get(order.getId())))));
    }

    public OrderResponse getOrder(Long userId, Long orderId) {
        return orderRepository.findByIdAndUserId(orderId, userId)
                .map(order -> OrderResponse.from(order, findShipment(order)))
                .orElseThrow(OrderService::notFound);
    }
}
