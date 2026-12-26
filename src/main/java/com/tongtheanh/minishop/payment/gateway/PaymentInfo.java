package com.tongtheanh.minishop.payment.gateway;

import com.tongtheanh.minishop.payment.PaymentProvider;
import java.time.Instant;

public record PaymentInfo(PaymentProvider provider, Long orderId, long amount, String transferContent,
                          String qrUrl, Instant expiresAt) {
}
