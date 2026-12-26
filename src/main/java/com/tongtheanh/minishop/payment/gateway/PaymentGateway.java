package com.tongtheanh.minishop.payment.gateway;

import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.payment.PaymentProvider;
import java.util.Optional;
import org.springframework.http.HttpHeaders;

// To support another gateway, add a class and choose it with app.payment.provider.
public interface PaymentGateway {

    PaymentProvider provider();

    PaymentInfo createPayment(Order order);

    // Checks the signature first. Empty means that no money arrived, so there is nothing to do.
    Optional<PaymentNotification> readWebhook(HttpHeaders headers, byte[] body);
}
