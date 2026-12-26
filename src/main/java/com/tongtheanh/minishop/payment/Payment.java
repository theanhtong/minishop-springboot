package com.tongtheanh.minishop.payment;

import com.tongtheanh.minishop.order.Order;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    @Enumerated(EnumType.STRING)
    private PaymentProvider provider;

    private String transactionId;

    private long amount;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    private Instant createdAt = Instant.now();

    public Payment(Order order, PaymentProvider provider, String transactionId, long amount, PaymentStatus status) {
        this.order = order;
        this.provider = provider;
        this.transactionId = transactionId;
        this.amount = amount;
        this.status = status;
    }
}
