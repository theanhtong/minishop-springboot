package com.tongtheanh.minishop.event;

import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    // The lock stops two running apps from sending the same events.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<OutboxEvent> findBySentAtIsNullOrderById(Limit limit);

    long countBySentAtIsNull();
}
