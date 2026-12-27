package com.tongtheanh.minishop.order;

import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.shipment.ShipmentService;
import com.tongtheanh.minishop.shipment.dto.ReturnRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;
    private final ShipmentService shipmentService;

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id) {
        return orderService.cancelOrder(id);
    }

    @PostMapping("/{id}/ship")
    public OrderResponse ship(@PathVariable Long id) {
        return shipmentService.ship(id);
    }

    @PostMapping("/{id}/delivered")
    public OrderResponse delivered(@PathVariable Long id) {
        return shipmentService.deliver(id);
    }

    @PostMapping("/{id}/delivery-failed")
    public OrderResponse deliveryFailed(@PathVariable Long id) {
        return shipmentService.failDelivery(id);
    }

    @PostMapping("/{id}/returned")
    public OrderResponse returned(@PathVariable Long id, @Valid @RequestBody ReturnRequest request) {
        return shipmentService.receiveReturn(id, request.items());
    }
}
