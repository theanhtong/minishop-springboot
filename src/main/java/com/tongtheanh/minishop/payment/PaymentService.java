package com.tongtheanh.minishop.payment;

import com.tongtheanh.minishop.event.EventType;
import com.tongtheanh.minishop.event.OutboxService;
import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.order.OrderRepository;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.payment.gateway.PaymentGateway;
import com.tongtheanh.minishop.payment.gateway.PaymentInfo;
import com.tongtheanh.minishop.payment.gateway.PaymentNotification;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentGateway gateway;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final OutboxService outboxService;

    public PaymentInfo getPaymentInfo(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.isPending() || order.getPaymentMethod() != PaymentMethod.BANK_TRANSFER
                || order.getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is not waiting for a bank transfer");
        }
        return gateway.createPayment(order);
    }

    @Transactional
    public void handleWebhook(HttpHeaders headers, byte[] body) {
        gateway.readWebhook(headers, body).ifPresent(this::receiveMoney);
    }

    // Money that cannot pay an order is kept as REFUND_REQUIRED, never thrown away.
    private void receiveMoney(PaymentNotification notification) {
        Order order = notification.orderId() == null ? null
                : orderRepository.findByIdForUpdate(notification.orderId()).orElse(null);
        boolean paysTheOrder = order != null && order.isPending()
                && order.getPaymentMethod() == PaymentMethod.BANK_TRANSFER
                && order.getTotalAmount() == notification.amount();
        PaymentStatus status = paysTheOrder ? PaymentStatus.PAID : PaymentStatus.REFUND_REQUIRED;

        if (!save(order, gateway.provider(), notification.transactionId(), notification.amount(), status)) {
            log.info("Transaction {} was already handled", notification.transactionId());
            return;
        }
        if (paysTheOrder) {
            markPaid(order);
        } else {
            log.warn("Transaction {} needs a refund", notification.transactionId());
        }
    }

    @Transactional
    public OrderResponse confirmCash(Long orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.isPending() || order.getPaymentMethod() != PaymentMethod.COD) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending COD orders can be confirmed");
        }
        save(order, null, "COD-" + orderId, order.getTotalAmount(), PaymentStatus.PAID);
        markPaid(order);
        return OrderResponse.from(order);
    }

    private void markPaid(Order order) {
        order.markPaid();
        outboxService.save(order, EventType.ORDER_PAID);
    }

    private boolean save(Order order, PaymentProvider provider, String transactionId, long amount,
                         PaymentStatus status) {
        return paymentRepository.insertOnce(order == null ? null : order.getId(),
                provider == null ? null : provider.name(), transactionId, amount, status.name()) == 1;
    }
}
