package com.tongtheanh.minishop.shipment;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

// Plays the delivery company. Returned goods still wait for an admin, because someone must check them.
@Slf4j
@Component
@ConditionalOnProperty(name = "app.shipment-simulator.enabled", havingValue = "true")
public class ShipmentSimulatorJob {

    private static final Limit BATCH_SIZE = Limit.of(100);

    private final ShipmentRepository shipmentRepository;
    private final ShipmentService shipmentService;
    private final Duration stepTime;
    private final double failureRate;

    public ShipmentSimulatorJob(ShipmentRepository shipmentRepository, ShipmentService shipmentService,
                                @Value("${app.shipment-simulator.step-time}") Duration stepTime,
                                @Value("${app.shipment-simulator.failure-rate}") double failureRate) {
        this.shipmentRepository = shipmentRepository;
        this.shipmentService = shipmentService;
        this.stepTime = stepTime;
        this.failureRate = failureRate;
    }

    @Scheduled(initialDelayString = "${app.shipment-simulator.interval}",
            fixedDelayString = "${app.shipment-simulator.interval}")
    public void moveShipments() {
        Instant before = Instant.now().minus(stepTime);
        forEach(shipmentRepository.findOrderIdsShippedBefore(before, BATCH_SIZE), this::finishDelivery);
        forEach(shipmentRepository.findOrderIdsPreparedBefore(before, BATCH_SIZE), shipmentService::ship);
    }

    private void finishDelivery(Long orderId) {
        if (ThreadLocalRandom.current().nextDouble() < failureRate) {
            shipmentService.failDelivery(orderId);
        } else {
            shipmentService.deliver(orderId);
        }
    }

    private void forEach(List<Long> orderIds, Consumer<Long> action) {
        for (Long orderId : orderIds) {
            try {
                action.accept(orderId);
            } catch (ResponseStatusException e) {
                log.info("Skipped order {}: {}", orderId, e.getReason());
            } catch (RuntimeException e) {
                log.error("Could not move the shipment of order {}", orderId, e);
            }
        }
    }
}
