package com.tongtheanh.minishop.shipment.dto;

import com.tongtheanh.minishop.shipment.Shipment;
import com.tongtheanh.minishop.shipment.ShipmentStatus;
import java.time.Instant;

public record ShipmentResponse(ShipmentStatus status, Instant createdAt, Instant shippedAt,
                               Instant deliveredAt, Instant returnedAt) {

    public static ShipmentResponse from(Shipment shipment) {
        return new ShipmentResponse(shipment.getStatus(), shipment.getCreatedAt(), shipment.getShippedAt(),
                shipment.getDeliveredAt(), shipment.getReturnedAt());
    }
}
