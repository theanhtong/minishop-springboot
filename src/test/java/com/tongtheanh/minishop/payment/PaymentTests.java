package com.tongtheanh.minishop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.cart.CartService;
import com.tongtheanh.minishop.order.OrderExpiryJob;
import com.tongtheanh.minishop.order.OrderService;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.payment.gateway.HmacSigner;
import com.tongtheanh.minishop.payment.gateway.SimulatorGateway;
import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import com.tongtheanh.minishop.support.IntegrationTest;
import com.tongtheanh.minishop.user.User;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

class PaymentTests extends IntegrationTest {

    private static final long TOTAL = 500_000;

    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderExpiryJob expiryJob;
    @Autowired
    private CartService cartService;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private HmacSigner signer;
    @Autowired
    private JsonMapper json;

    private User customer;
    private Long product;

    @BeforeEach
    void createCustomerAndProduct() {
        customer = newCustomer();
        product = productRepository.save(new Product("Mouse", TOTAL / 2, 10)).getId();
    }

    @Test
    void theRightAmountPaysTheOrder() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);

        pay(order, TOTAL, newId()).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));

        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(payments(order)).containsExactly("PAID");
        assertThat(paidEvents(order)).isEqualTo(1);
        assertThat(stock()).isEqualTo(8);
    }

    @Test
    void theSimulatorPaysThroughTheWebhook() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);

        mvc.perform(post("/simulator/transfers").header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\": %d, \"amount\": %d}".formatted(order, TOTAL)))
                .andExpect(status().isOk());

        assertThat(orderStatus(order)).isEqualTo("PAID");
    }

    @Test
    void rejectsAWrongSignature() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        byte[] body = webhook(order, TOTAL, newId(), true);
        byte[] changed = webhook(order, TOTAL + 1, newId(), true);

        send(body, "wrong").andExpect(status().isUnauthorized());
        send(changed, signer.sign(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/payments/webhook").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        assertThat(orderStatus(order)).isEqualTo("PENDING");
        assertThat(payments(order)).isEmpty();
    }

    @Test
    void ignoresAFailedTransaction() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        byte[] body = webhook(order, TOTAL, newId(), false);

        send(body, signer.sign(body)).andExpect(status().isOk());

        assertThat(orderStatus(order)).isEqualTo("PENDING");
        assertThat(payments(order)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(longs = {TOTAL - 1, TOTAL + 1})
    void aWrongAmountNeedsARefundAndTheOrderCanStillBePaid(long amount) throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);

        pay(order, amount, newId()).andExpect(status().isOk());
        assertThat(orderStatus(order)).isEqualTo("PENDING");

        pay(order, TOTAL, newId());
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(payments(order)).containsExactly("REFUND_REQUIRED", "PAID");
    }

    @Test
    void aSecondPaymentNeedsARefund() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);

        pay(order, TOTAL, newId());
        pay(order, TOTAL, newId()).andExpect(status().isOk());

        assertThat(payments(order)).containsExactly("PAID", "REFUND_REQUIRED");
        assertThat(paidEvents(order)).isEqualTo(1);
    }

    @Test
    void moneyForAnUnknownOrderIsKept() throws Exception {
        String transaction = newId();

        pay(999_999L, TOTAL, transaction).andExpect(status().isOk());

        assertThat(jdbc.queryForMap("select order_id, status from payments where transaction_id = ?", transaction))
                .containsEntry("order_id", null).containsEntry("status", "REFUND_REQUIRED");
    }

    @Test
    void aRepeatedWebhookIsHandledOnce() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        String transaction = newId();
        Callable<?> webhook = () -> pay(order, TOTAL, transaction).andExpect(status().isOk());

        assertThat(runTogether(Collections.nCopies(20, webhook))).isEmpty();

        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(payments(order)).containsExactly("PAID");
        assertThat(paidEvents(order)).isEqualTo(1);
    }

    @Test
    void anExpiredOrderReturnsItsStockOnce() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        assertThat(stock()).isEqualTo(8);
        expiryJob.cancelExpiredOrders();
        assertThat(orderStatus(order)).isEqualTo("PENDING");

        expire(order);
        Callable<?> job = () -> {
            expiryJob.cancelExpiredOrders();
            return null;
        };
        assertThat(runTogether(Collections.nCopies(10, job))).isEmpty();

        assertThat(orderStatus(order)).isEqualTo("CANCELLED");
        assertThat(stock()).isEqualTo(10);
    }

    @Test
    void moneyAfterCancelNeedsARefund() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        expire(order);
        expiryJob.cancelExpiredOrders();

        pay(order, TOTAL, newId()).andExpect(status().isOk());

        assertThat(orderStatus(order)).isEqualTo("CANCELLED");
        assertThat(payments(order)).containsExactly("REFUND_REQUIRED");
        assertThat(paidEvents(order)).isZero();
        assertThat(stock()).isEqualTo(10);
    }

    @Test
    void payingAtTheSameMomentAsTheExpiryHasOneWinner() throws Exception {
        List<Long> orders = new ArrayList<>();
        List<Callable<?>> tasks = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            customer = newCustomer();
            product = productRepository.save(new Product("Mouse", TOTAL / 2, 10)).getId();
            Long order = newOrder(PaymentMethod.BANK_TRANSFER);
            expire(order);
            orders.add(order);
            tasks.add(() -> pay(order, TOTAL, newId()).andExpect(status().isOk()));
            tasks.add(() -> orderService.cancelIfUnpaid(order));
        }

        assertThat(runTogether(tasks)).isEmpty();

        for (Long order : orders) {
            boolean paid = orderStatus(order).equals("PAID");
            assertThat(payments(order)).containsExactly(paid ? "PAID" : "REFUND_REQUIRED");
            assertThat(paidEvents(order)).isEqualTo(paid ? 1 : 0);
            assertThat(jdbc.queryForObject("""
                    select p.stock from products p join order_items i on i.product_id = p.id
                    where i.order_id = ?""", Integer.class, order)).isEqualTo(paid ? 8 : 10);
        }
    }

    @Test
    void adminConfirmsCashOnDelivery() throws Exception {
        Long order = newOrder(PaymentMethod.COD);
        expiryJob.cancelExpiredOrders();
        assertThat(orderStatus(order)).isEqualTo("PENDING");

        adminPost(order, "confirm-cash").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.expiresAt").isEmpty());
        adminPost(order, "confirm-cash").andExpect(status().isConflict());
        adminPost(order, "cancel").andExpect(status().isConflict());

        assertThat(payments(order)).containsExactly("PAID");
        assertThat(jdbc.queryForObject("select provider from payments where order_id = ?", String.class, order))
                .isNull();
        assertThat(paidEvents(order)).isEqualTo(1);
        assertThat(stock()).isEqualTo(8);
    }

    @Test
    void adminCancelsCashOnDelivery() throws Exception {
        Long order = newOrder(PaymentMethod.COD);

        adminPost(order, "cancel").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        adminPost(order, "cancel").andExpect(status().isConflict());

        assertThat(stock()).isEqualTo(10);
    }

    @Test
    void adminActionsAreOnlyForAdminsAndCodOrders() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);

        adminPost(order, "confirm-cash").andExpect(status().isConflict());
        adminPost(order, "cancel").andExpect(status().isConflict());
        adminPost(999_999L, "cancel").andExpect(status().isNotFound());
        mvc.perform(post("/admin/orders/" + order + "/confirm-cash")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    void aBankTransferForACodOrderNeedsARefund() throws Exception {
        Long order = newOrder(PaymentMethod.COD);

        pay(order, TOTAL, newId());

        assertThat(orderStatus(order)).isEqualTo("PENDING");
        assertThat(payments(order)).containsExactly("REFUND_REQUIRED");
    }

    @Test
    void showsPaymentInfoOnlyWhileTheOrderWaitsForMoney() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        Long cod = newOrder(PaymentMethod.COD);

        paymentInfo(customer, order).andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(TOTAL));
        paymentInfo(newCustomer(), order).andExpect(status().isNotFound());
        paymentInfo(customer, cod).andExpect(status().isConflict());
        expire(order);
        paymentInfo(customer, order).andExpect(status().isConflict());
    }

    private Long newOrder(PaymentMethod method) {
        cartService.setItem(customer.getId(), product, 2);
        return orderService.placeOrder(customer.getId(), UUID.randomUUID(), method).id();
    }

    private void expire(Long order) {
        jdbc.update("update orders set expires_at = now() - interval '1 second' where id = ?", order);
    }

    private ResultActions pay(Long order, long amount, String transaction) throws Exception {
        byte[] body = webhook(order, amount, transaction, true);
        return send(body, signer.sign(body));
    }

    private byte[] webhook(Long order, long amount, String transaction, boolean success) {
        return json.writeValueAsBytes(new SimulatorGateway.Webhook(transaction, order, amount, success));
    }

    private ResultActions send(byte[] body, String signature) throws Exception {
        return mvc.perform(post("/payments/webhook").contentType(MediaType.APPLICATION_JSON)
                .header(SimulatorGateway.SIGNATURE_HEADER, signature).content(body));
    }

    private ResultActions adminPost(Long order, String action) throws Exception {
        return mvc.perform(post("/admin/orders/" + order + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin())));
    }

    private ResultActions paymentInfo(User user, Long order) throws Exception {
        return mvc.perform(get("/orders/" + order + "/payment").header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }

    private String orderStatus(Long order) {
        return jdbc.queryForObject("select status from orders where id = ?", String.class, order);
    }

    private List<String> payments(Long order) {
        return jdbc.queryForList("select status from payments where order_id = ? order by id", String.class, order);
    }

    private int paidEvents(Long order) {
        return jdbc.queryForObject("select count(*) from outbox_events where order_id = ? and type = 'ORDER_PAID'",
                Integer.class, order);
    }

    private int stock() {
        return jdbc.queryForObject("select stock from products where id = ?", Integer.class, product);
    }
}
