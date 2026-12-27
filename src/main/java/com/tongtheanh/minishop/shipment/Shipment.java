package com.tongtheanh.minishop.shipment;

import com.tongtheanh.minishop.order.Order;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "shipments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    @Enumerated(EnumType.STRING)
    private ShipmentStatus status = ShipmentStatus.PREPARING;

    private Instant createdAt = Instant.now();

    private Instant shippedAt;

    private Instant deliveredAt;

    private Instant returnedAt;

    public Shipment(Order order) {
        this.order = order;
    }

    public void ship() {
        move(ShipmentStatus.PREPARING, ShipmentStatus.SHIPPING);
        shippedAt = Instant.now();
    }

    public void deliver() {
        move(ShipmentStatus.SHIPPING, ShipmentStatus.DELIVERED);
        deliveredAt = Instant.now();
    }

    public void failDelivery() {
        move(ShipmentStatus.SHIPPING, ShipmentStatus.RETURNING);
    }

    public void receiveReturn() {
        move(ShipmentStatus.RETURNING, ShipmentStatus.RETURNED);
        returnedAt = Instant.now();
    }

    public void cancel() {
        move(ShipmentStatus.PREPARING, ShipmentStatus.CANCELLED);
    }

    private void move(ShipmentStatus from, ShipmentStatus to) {
        if (status != from) {
            throw new IllegalStateException("Shipment " + id + " is " + status + ", not " + from);
        }
        status = to;
    }
}
