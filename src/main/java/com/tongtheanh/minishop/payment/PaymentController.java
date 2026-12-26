package com.tongtheanh.minishop.payment;

import com.tongtheanh.minishop.payment.gateway.PaymentInfo;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @GetMapping("/orders/{id}/payment")
    public PaymentInfo getPaymentInfo(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return paymentService.getPaymentInfo(Long.valueOf(jwt.getSubject()), id);
    }

    @PostMapping("/payments/webhook")
    @SecurityRequirements
    public Map<String, Boolean> webhook(@RequestHeader HttpHeaders headers, @RequestBody byte[] body) {
        paymentService.handleWebhook(headers, body);
        return Map.of("success", true);
    }
}
