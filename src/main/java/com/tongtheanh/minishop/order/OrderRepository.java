package com.tongtheanh.minishop.order;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = {"items", "items.product"})
    Optional<Order> findByUserIdAndIdempotencyKey(Long userId, UUID idempotencyKey);

    @EntityGraph(attributePaths = {"items", "items.product"})
    Optional<Order> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = "user")
    Optional<Order> findWithUserById(Long id);

    @EntityGraph(attributePaths = {"user", "items", "items.product"})
    List<Order> findWithItemsByIdIn(List<Long> ids);

    Page<Order> findByUserId(Long userId, Pageable pageable);

    // Every change of an order or its shipment locks the order first, so they run one after another.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT o.id FROM Order o WHERE o.status = PENDING AND o.expiresAt <= :now ORDER BY o.expiresAt")
    List<Long> findExpiredIds(@Param("now") Instant now, Limit limit);

    long countByUserIdAndStatus(Long userId, OrderStatus status);
}
