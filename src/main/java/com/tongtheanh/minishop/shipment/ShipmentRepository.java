package com.tongtheanh.minishop.shipment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    Optional<Shipment> findByOrderId(Long orderId);

    List<Shipment> findByOrderIdIn(List<Long> orderIds);

    @Query("SELECT s.order.id FROM Shipment s WHERE s.status = PREPARING AND s.createdAt <= :time ORDER BY s.createdAt")
    List<Long> findOrderIdsPreparedBefore(@Param("time") Instant time, Limit limit);

    @Query("SELECT s.order.id FROM Shipment s WHERE s.status = SHIPPING AND s.shippedAt <= :time ORDER BY s.shippedAt")
    List<Long> findOrderIdsShippedBefore(@Param("time") Instant time, Limit limit);
}
