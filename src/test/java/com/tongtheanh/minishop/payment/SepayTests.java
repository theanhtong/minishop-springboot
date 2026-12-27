package com.tongtheanh.minishop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.cart.CartService;
import com.tongtheanh.minishop.order.OrderService;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.payment.gateway.SepayGateway;
import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import com.tongtheanh.minishop.support.IntegrationTest;
import com.tongtheanh.minishop.user.User;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

@TestPropertySource(properties = {
        "app.payment.provider=sepay",
        "app.payment.sepay.bank=Vietcombank",
        "app.payment.sepay.account=0000000000"
})
class SepayTests extends IntegrationTest {

    private static final AtomicLong TRANSACTION_ID = new AtomicLong(92704);

    @Autowired
    private OrderService orderService;
    @Autowired
    private CartService cartService;
    @Autowired
    private ProductRepository productRepository;

    private User customer;
    private Long order;

    @BeforeEach
    void placeOrder() {
        customer = newCustomer();
        Long product = productRepository.save(new Product("Mouse", 250_000, 10)).getId();
        cartService.setItem(customer.getId(), product, 1);
        order = orderService.placeOrder(customer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT).id();
    }

    @Test
    void showsAQrCode() throws Exception {
        mvc.perform(get("/orders/" + order + "/payment").header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferContent").value("MS" + order))
                .andExpect(jsonPath("$.qrUrl").value("https://vietqr.app/img?acc=0000000000&bank=Vietcombank"
                        + "&amount=250000&des=MS" + order));
    }

    @ParameterizedTest
    @ValueSource(strings = {"MS%d", "ms%d chuyen tien", "MBVCB.123456.MS%d.CT tu 0123 toi 0456"})
    void findsTheOrderInTheTransferContent(String text) throws Exception {
        send(body("null", text.formatted(order), "in"), now())
                .andExpect(status().isOk())
                .andExpect(content().json("{\"success\": true}"));

        assertThat(orderStatus()).isEqualTo("PAID");
    }

    @Test
    void usesThePaymentCodeFirst() throws Exception {
        send(body("\"MS" + order + "\"", "MS999999", "in"), now()).andExpect(status().isOk());

        assertThat(orderStatus()).isEqualTo("PAID");
    }

    @Test
    void keepsMoneyWithoutAnOrderCode() throws Exception {
        send(body("null", "tien an trua", "in"), now()).andExpect(status().isOk());

        assertThat(orderStatus()).isEqualTo("PENDING");
        assertThat(jdbc.queryForMap("select order_id, provider, status from payments where transaction_id = ?",
                Long.toString(TRANSACTION_ID.get())))
                .containsEntry("order_id", null).containsEntry("provider", "SEPAY")
                .containsEntry("status", "REFUND_REQUIRED");
    }

    @Test
    void ignoresMoneyThatGoesOut() throws Exception {
        send(body("null", "MS" + order, "out"), now()).andExpect(status().isOk());

        assertThat(orderStatus()).isEqualTo("PENDING");
    }

    @Test
    void rejectsOldAndUnsignedWebhooks() throws Exception {
        String body = body("null", "MS" + order, "in");

        send(body, now() - 600).andExpect(status().isUnauthorized());
        send(body, now(), "sha256=wrong").andExpect(status().isUnauthorized());
        mvc.perform(post("/payments/webhook").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        assertThat(orderStatus()).isEqualTo("PENDING");
    }

    @Test
    void theSimulatorIsOff() throws Exception {
        mvc.perform(post("/simulator/transfers").header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"orderId\": 1, \"amount\": 1}"))
                .andExpect(status().isNotFound());
    }

    private String body(String code, String content, String transferType) {
        return """
                {"id": %d, "gateway": "Vietcombank", "transactionDate": "2024-07-02 11:08:33",
                 "accountNumber": "0000000000", "subAccount": "", "code": %s, "content": "%s",
                 "transferType": "%s", "description": "", "transferAmount": 250000, "accumulated": 0,
                 "referenceCode": "FT24012345678"}""".formatted(
                TRANSACTION_ID.incrementAndGet(), code, content, transferType);
    }

    private ResultActions send(String body, long timestamp) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-webhook-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] hash = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
        return send(body, timestamp, "sha256=" + HexFormat.of().formatHex(hash));
    }

    private ResultActions send(String body, long timestamp, String signature) throws Exception {
        return mvc.perform(post("/payments/webhook").contentType(MediaType.APPLICATION_JSON)
                .header(SepayGateway.TIMESTAMP_HEADER, timestamp)
                .header(SepayGateway.SIGNATURE_HEADER, signature)
                .content(body));
    }

    private static long now() {
        return Instant.now().getEpochSecond();
    }

    private String orderStatus() {
        return jdbc.queryForObject("select status from orders where id = ?", String.class, order);
    }
}
