package com.tongtheanh.minishop.event;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEvent.Key> {

    // The index starts with the consumer. Without it, this reads the whole table.
    List<ProcessedEvent> findByIdConsumerInAndIdEventIdIn(List<String> consumers, List<Long> eventIds);

    // Returns 0 when this consumer already handled the event.
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO processed_events (consumer, event_id) VALUES (:consumer, :eventId)
            ON CONFLICT DO NOTHING""", nativeQuery = true)
    int insertOnce(@Param("consumer") String consumer, @Param("eventId") Long eventId);
}
