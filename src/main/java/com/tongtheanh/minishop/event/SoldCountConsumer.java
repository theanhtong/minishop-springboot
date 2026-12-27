package com.tongtheanh.minishop.event;

import com.tongtheanh.minishop.product.ProductService;
import java.util.Comparator;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class SoldCountConsumer {

    static final String GROUP = "sold-count";

    private final ProcessedEventRepository processedEventRepository;
    private final ProductService productService;
    private final JsonMapper json;

    // One transaction: the event is marked as handled and counted together, or not at all.
    @KafkaListener(topics = KafkaConfig.TOPIC, groupId = GROUP)
    @Transactional
    public void handle(String message) {
        OrderEvent event = json.readValue(message, OrderEvent.class);
        if (event.type() != EventType.ORDER_DELIVERED
                || processedEventRepository.insertOnce(GROUP, event.id()) == 0) {
            return;
        }
        // Same product order as in placing an order, to avoid deadlocks.
        event.order().items().stream()
                .sorted(Comparator.comparing(OrderEventPayload.Item::productId))
                .forEach(item -> productService.addSold(item.productId(), item.quantity()));
    }
}
