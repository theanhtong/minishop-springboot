package com.tongtheanh.minishop.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    // Returns 0 when this transaction was already saved.
    @Modifying
    @Query(value = """
            INSERT INTO payments (order_id, provider, transaction_id, amount, status)
            VALUES (:orderId, :provider, :transactionId, :amount, :status)
            ON CONFLICT (provider, transaction_id) DO NOTHING""", nativeQuery = true)
    int insertOnce(@Param("orderId") Long orderId, @Param("provider") String provider,
                   @Param("transactionId") String transactionId, @Param("amount") long amount,
                   @Param("status") String status);

    @Modifying
    @Query(value = "UPDATE payments SET status = 'REFUND_REQUIRED' WHERE order_id = :orderId AND status = 'PAID'",
            nativeQuery = true)
    int markForRefund(@Param("orderId") Long orderId);
}
