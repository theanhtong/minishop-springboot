package com.tongtheanh.minishop.event.dto;

import com.tongtheanh.minishop.event.EventType;
import java.time.Instant;
import java.util.Map;

// handledBy: consumer name -> when it finished. A consumer that is not in the map did nothing yet.
public record EventResponse(Long id, EventType type, Long orderId, Instant createdAt, Instant sentAt,
                            Map<String, Instant> handledBy) {
}
