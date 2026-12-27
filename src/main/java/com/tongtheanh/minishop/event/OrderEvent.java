package com.tongtheanh.minishop.event;

// One Kafka message. The id is the same every time the event is sent, so consumers can skip duplicates.
public record OrderEvent(Long id, EventType type, OrderEventPayload order) {
}
