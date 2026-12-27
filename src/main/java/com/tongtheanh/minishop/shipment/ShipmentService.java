package com.tongtheanh.minishop.shipment;

import com.tongtheanh.minishop.event.EventType;
import com.tongtheanh.minishop.event.OutboxService;
import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.order.OrderItem;
import com.tongtheanh.minishop.order.OrderRepository;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.payment.PaymentService;
import com.tongtheanh.minishop.product.ProductService;
import com.tongtheanh.minishop.shipment.dto.ReturnRequest;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final OrderRepository orderRepository;
    private final PaymentService paymentService;
    private final ProductService productService;
    private final OutboxService outboxService;

    @Transactional
    public OrderResponse ship(Long orderId) {
        Shipment shipment = findForUpdate(orderId, ShipmentStatus.PREPARING);
        shipment.ship();
        return OrderResponse.from(shipment.getOrder(), shipment);
    }

    @Transactional
    public OrderResponse deliver(Long orderId) {
        Shipment shipment = findForUpdate(orderId, ShipmentStatus.SHIPPING);
        Order order = shipment.getOrder();
        shipment.deliver();
        if (order.getPaymentMethod() == PaymentMethod.COD) {
            paymentService.receiveCash(order);
        }
        outboxService.save(order, EventType.ORDER_DELIVERED);
        return OrderResponse.from(order, shipment);
    }

    // The goods are still on the road, so the stock does not change yet.
    @Transactional
    public OrderResponse failDelivery(Long orderId) {
        Shipment shipment = findForUpdate(orderId, ShipmentStatus.SHIPPING);
        shipment.failDelivery();
        return OrderResponse.from(shipment.getOrder(), shipment);
    }

    @Transactional
    public OrderResponse receiveReturn(Long orderId, List<ReturnRequest.Item> items) {
        Shipment shipment = findForUpdate(orderId, ShipmentStatus.RETURNING);
        Order order = shipment.getOrder();
        Map<Long, Integer> goodQuantities = checkReturnedItems(order, items);

        shipment.receiveReturn();
        order.cancel();
        paymentService.markForRefund(order);
        goodQuantities.forEach((productId, quantity) -> {
            if (quantity > 0) {
                productService.adjustStock(productId, quantity);
            }
        });
        return OrderResponse.from(order, shipment);
    }

    // Every product of the order must be checked once, so nothing is forgotten.
    private static Map<Long, Integer> checkReturnedItems(Order order, List<ReturnRequest.Item> items) {
        Map<Long, Integer> ordered = order.getItems().stream()
                .collect(Collectors.toMap(item -> item.getProduct().getId(), OrderItem::getQuantity));
        Map<Long, Integer> good = new TreeMap<>();
        items.forEach(item -> good.put(item.productId(), item.goodQuantity()));

        if (items.size() != good.size() || !good.keySet().equals(ordered.keySet())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "List every product of the order once");
        }
        good.forEach((productId, quantity) -> {
            if (quantity > ordered.get(productId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Product " + productId + " has only " + ordered.get(productId) + " in this order");
            }
        });
        return good;
    }

    // Locks the order, not the shipment, because cancelling and paying lock the order too.
    private Shipment findForUpdate(Long orderId, ShipmentStatus expected) {
        orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        return shipmentRepository.findByOrderId(orderId)
                .filter(shipment -> shipment.getStatus() == expected)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "The shipment of this order is not " + expected));
    }
}
