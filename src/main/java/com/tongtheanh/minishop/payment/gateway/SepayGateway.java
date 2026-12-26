package com.tongtheanh.minishop.payment.gateway;

import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.payment.PaymentProvider;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;

// Docs: https://developer.sepay.vn/vi/sepay-webhooks (use the HMAC-SHA256 option)
@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "sepay")
public class SepayGateway implements PaymentGateway {

    public static final String SIGNATURE_HEADER = "X-SePay-Signature";
    public static final String TIMESTAMP_HEADER = "X-SePay-Timestamp";

    private static final String SIGNATURE_PREFIX = "sha256=";
    private static final long MAX_AGE_SECONDS = Duration.ofMinutes(5).toSeconds();
    private static final String ORDER_PREFIX = "MS";
    private static final Pattern ORDER_CODE =
            Pattern.compile("\\b" + ORDER_PREFIX + "(\\d{1,18})\\b", Pattern.CASE_INSENSITIVE);

    record Webhook(long id, String code, String content, String transferType, long transferAmount) {
    }

    private final HmacSigner signer;
    private final JsonMapper json;
    private final String bank;
    private final String account;

    public SepayGateway(HmacSigner signer, JsonMapper json,
                        @Value("${app.payment.sepay.bank}") String bank,
                        @Value("${app.payment.sepay.account}") String account) {
        Assert.hasText(bank, "SEPAY_BANK is missing");
        Assert.hasText(account, "SEPAY_ACCOUNT is missing");
        this.signer = signer;
        this.json = json;
        this.bank = bank;
        this.account = account;
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.SEPAY;
    }

    @Override
    public PaymentInfo createPayment(Order order) {
        String content = ORDER_PREFIX + order.getId();
        String qrUrl = UriComponentsBuilder.fromUriString("https://vietqr.app/img")
                .queryParam("acc", account)
                .queryParam("bank", bank)
                .queryParam("amount", order.getTotalAmount())
                .queryParam("des", content)
                .encode().toUriString();
        return new PaymentInfo(provider(), order.getId(), order.getTotalAmount(), content, qrUrl,
                order.getExpiresAt());
    }

    @Override
    public Optional<PaymentNotification> readWebhook(HttpHeaders headers, byte[] body) {
        verify(headers, body);
        Webhook webhook = json.readValue(body, Webhook.class);
        if (!"in".equals(webhook.transferType())) {
            return Optional.empty();
        }
        Long orderId = findOrderId(webhook.code()).or(() -> findOrderId(webhook.content())).orElse(null);
        return Optional.of(new PaymentNotification(
                Long.toString(webhook.id()), orderId, webhook.transferAmount()));
    }

    private void verify(HttpHeaders headers, byte[] body) {
        String timestamp = headers.getFirst(TIMESTAMP_HEADER);
        String signature = headers.getFirst(SIGNATURE_HEADER);
        if (timestamp == null || !timestamp.matches("\\d{1,12}")
                || signature == null || !signature.startsWith(SIGNATURE_PREFIX)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid signature");
        }
        signer.verify(signature.substring(SIGNATURE_PREFIX.length()),
                (timestamp + ".").getBytes(StandardCharsets.UTF_8), body);
        if (Math.abs(Instant.now().getEpochSecond() - Long.parseLong(timestamp)) > MAX_AGE_SECONDS) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The webhook is too old");
        }
    }

    private static Optional<Long> findOrderId(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher matcher = ORDER_CODE.matcher(text);
        return matcher.find() ? Optional.of(Long.valueOf(matcher.group(1))) : Optional.empty();
    }
}
