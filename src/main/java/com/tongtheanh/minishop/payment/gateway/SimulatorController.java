package com.tongtheanh.minishop.payment.gateway;

import com.tongtheanh.minishop.payment.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

// Plays the bank: "sends" money and calls our webhook with a real signature.
@RestController
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "simulator")
@RequiredArgsConstructor
public class SimulatorController {

    // Send the same transactionId twice to try a repeated webhook.
    public record TransferRequest(@NotNull Long orderId, @Positive long amount, @Size(max = 100) String transactionId) {
    }

    private final PaymentService paymentService;
    private final HmacSigner signer;
    private final JsonMapper json;

    @PostMapping("/simulator/transfers")
    public SimulatorGateway.Webhook transfer(@Valid @RequestBody TransferRequest request) {
        String transactionId = request.transactionId() == null
                ? UUID.randomUUID().toString() : request.transactionId();
        SimulatorGateway.Webhook webhook =
                new SimulatorGateway.Webhook(transactionId, request.orderId(), request.amount(), true);
        byte[] body = json.writeValueAsBytes(webhook);
        HttpHeaders headers = new HttpHeaders();
        headers.set(SimulatorGateway.SIGNATURE_HEADER, signer.sign(body));
        paymentService.handleWebhook(headers, body);
        return webhook;
    }
}
