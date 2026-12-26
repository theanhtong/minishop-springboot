package com.tongtheanh.minishop.event;

import com.tongtheanh.minishop.order.Order;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final JsonMapper json;

    // MANDATORY: the event must be saved in the same transaction as the order.
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(Order order, EventType type) {
        String payload = json.writeValueAsString(OrderEventPayload.from(order));
        outboxEventRepository.save(new OutboxEvent(order, type, payload));
    }
}
