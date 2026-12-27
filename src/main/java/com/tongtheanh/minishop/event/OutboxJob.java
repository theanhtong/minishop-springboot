package com.tongtheanh.minishop.event;

import java.util.concurrent.ExecutionException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxJob {

    private static final Limit BATCH_SIZE = Limit.of(100);

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    // An event is marked as sent only after Kafka has it. If the app stops in between,
    // the event is sent again, so it can arrive twice but is never lost.
    @Scheduled(initialDelayString = "${app.outbox-interval}", fixedDelayString = "${app.outbox-interval}")
    @Transactional
    public void sendEvents() {
        for (OutboxEvent event : outboxEventRepository.findBySentAtIsNullOrderById(BATCH_SIZE)) {
            try {
                send(event);
                event.markSent();
            } catch (KafkaException | ExecutionException e) {
                // Stop here to keep the order of the events. The next run tries again.
                log.warn("Could not send event {}: {}", event.getId(), e.getMessage());
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    // Events with the same key go to the same partition, so the events of one order stay in order.
    private void send(OutboxEvent event) throws ExecutionException, InterruptedException {
        OrderEventPayload payload = json.readValue(event.getPayload(), OrderEventPayload.class);
        String message = json.writeValueAsString(new OrderEvent(event.getId(), event.getType(), payload));
        kafka.send(KafkaConfig.TOPIC, payload.orderId().toString(), message).get();
    }
}
