package com.tongtheanh.minishop.payment.gateway;

// orderId is null when the transfer does not say which order it pays.
public record PaymentNotification(String transactionId, Long orderId, long amount) {
}
