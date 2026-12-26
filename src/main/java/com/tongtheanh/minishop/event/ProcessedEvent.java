package com.tongtheanh.minishop.event;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "processed_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProcessedEvent {

    @EmbeddedId
    private Key id;

    private Instant processedAt = Instant.now();

    public ProcessedEvent(String consumer, long eventId) {
        this.id = new Key(consumer, eventId);
    }

    @Embeddable
    public record Key(String consumer, Long eventId) {
    }
}
