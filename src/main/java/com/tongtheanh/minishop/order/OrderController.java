package com.tongtheanh.minishop.order;

import com.tongtheanh.minishop.common.PageResponse;
import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.order.dto.OrderSummaryResponse;
import com.tongtheanh.minishop.order.dto.PlaceOrderRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse placeOrder(@AuthenticationPrincipal Jwt jwt,
                                    @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                    @Valid @RequestBody PlaceOrderRequest request) {
        return orderService.placeOrder(Long.valueOf(jwt.getSubject()), idempotencyKey,
                request.paymentMethod(), request.recipient());
    }

    @GetMapping
    public PageResponse<OrderSummaryResponse> getOrders(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return orderService.getOrders(Long.valueOf(jwt.getSubject()), page, size);
    }

    @GetMapping("/{id}")
    public OrderResponse getOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.getOrder(Long.valueOf(jwt.getSubject()), id);
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.cancelMyOrder(Long.valueOf(jwt.getSubject()), id);
    }
}
