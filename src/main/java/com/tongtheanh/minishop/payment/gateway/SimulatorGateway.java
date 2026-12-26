package com.tongtheanh.minishop.payment.gateway;

import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.payment.PaymentProvider;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "simulator")
@RequiredArgsConstructor
public class SimulatorGateway implements PaymentGateway {

    public static final String SIGNATURE_HEADER = "X-Simulator-Signature";

    public record Webhook(String transactionId, Long orderId, long amount, boolean success) {
    }

    private final HmacSigner signer;
    private final JsonMapper json;

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.SIMULATOR;
    }

    @Override
    public PaymentInfo createPayment(Order order) {
        return new PaymentInfo(provider(), order.getId(), order.getTotalAmount(), null, null, order.getExpiresAt());
    }

    @Override
    public Optional<PaymentNotification> readWebhook(HttpHeaders headers, byte[] body) {
        signer.verify(headers.getFirst(SIGNATURE_HEADER), body);
        Webhook webhook = json.readValue(body, Webhook.class);
        if (!webhook.success()) {
            return Optional.empty();
        }
        return Optional.of(new PaymentNotification(webhook.transactionId(), webhook.orderId(), webhook.amount()));
    }
}
