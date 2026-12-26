package com.tongtheanh.minishop.order;

import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.payment.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    @PostMapping("/{id}/confirm-cash")
    public OrderResponse confirmCash(@PathVariable Long id) {
        return paymentService.confirmCash(id);
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id) {
        return orderService.cancelCodOrder(id);
    }
}
