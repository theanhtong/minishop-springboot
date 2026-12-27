package com.tongtheanh.minishop.event;

import com.tongtheanh.minishop.common.PageResponse;
import com.tongtheanh.minishop.event.dto.EventResponse;
import com.tongtheanh.minishop.event.dto.EventsResponse;
import com.tongtheanh.minishop.order.Order;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class OutboxService {

    private static final List<String> CONSUMERS = List.of(EmailConsumer.GROUP, SoldCountConsumer.GROUP);

    private final OutboxEventRepository outboxEventRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final JsonMapper json;

    // MANDATORY: the event must be saved in the same transaction as the order.
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(Order order, EventType type) {
        String payload = json.writeValueAsString(OrderEventPayload.from(order));
        outboxEventRepository.save(new OutboxEvent(order, type, payload));
    }

    @Transactional(readOnly = true)
    public EventsResponse getEvents(int page, int size) {
        Page<OutboxEvent> events = outboxEventRepository.findAll(
                PageRequest.of(page, size, Sort.by("id").descending()));
        List<Long> ids = events.map(OutboxEvent::getId).toList();
        Map<Long, Map<String, Instant>> handledBy = processedEventRepository
                .findByIdConsumerInAndIdEventIdIn(CONSUMERS, ids).stream()
                .collect(Collectors.groupingBy(processed -> processed.getId().eventId(),
                        Collectors.toMap(processed -> processed.getId().consumer(), ProcessedEvent::getProcessedAt)));
        return new EventsResponse(outboxEventRepository.countBySentAtIsNull(),
                PageResponse.from(events.map(event -> new EventResponse(event.getId(), event.getType(),
                        event.getOrder().getId(), event.getCreatedAt(), event.getSentAt(),
                        handledBy.getOrDefault(event.getId(), Map.of())))));
    }
}
