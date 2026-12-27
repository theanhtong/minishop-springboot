package com.tongtheanh.minishop.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.cart.CartService;
import com.tongtheanh.minishop.order.OrderExpiryJob;
import com.tongtheanh.minishop.order.OrderService;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import com.tongtheanh.minishop.support.IntegrationTest;
import com.tongtheanh.minishop.user.User;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

class ShipmentTests extends IntegrationTest {

    @Autowired
    private OrderService orderService;
    @Autowired
    private ShipmentService shipmentService;
    @Autowired
    private ShipmentRepository shipmentRepository;
    @Autowired
    private OrderExpiryJob expiryJob;
    @Autowired
    private CartService cartService;
    @Autowired
    private ProductRepository productRepository;

    private User customer;
    private Long mouse;
    private Long cable;

    @BeforeEach
    void createCustomerAndProducts() {
        customer = newCustomer();
        mouse = productRepository.save(new Product("Mouse", 1000, 10)).getId();
        cable = productRepository.save(new Product("Cable", 1000, 10)).getId();
    }

    @Test
    void aBankTransferOrderIsPreparedAfterThePayment() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        assertThat(shipments(order)).isEmpty();
        admin(order, "ship").andExpect(status().isConflict());

        pay(order);

        assertThat(shipments(order)).containsExactly("PREPARING");
    }

    @Test
    void deliversAPaidOrder() throws Exception {
        Long order = paidOrder();

        admin(order, "ship").andExpect(status().isOk())
                .andExpect(jsonPath("$.shipment.status").value("SHIPPING"))
                .andExpect(jsonPath("$.shipment.shippedAt").isNotEmpty());
        admin(order, "delivered").andExpect(status().isOk())
                .andExpect(jsonPath("$.shipment.status").value("DELIVERED"))
                .andExpect(jsonPath("$.status").value("PAID"));

        assertThat(events(order)).containsExactly("ORDER_CREATED", "ORDER_PAID", "ORDER_DELIVERED");
        assertThat(stock(mouse)).isEqualTo(8);
    }

    @Test
    void codIsPaidWhenItIsDelivered() throws Exception {
        Long order = newOrder(PaymentMethod.COD);
        expiryJob.cancelExpiredOrders();

        admin(order, "ship").andExpect(jsonPath("$.status").value("PENDING"));
        admin(order, "delivered").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
        admin(order, "delivered").andExpect(status().isConflict());

        assertThat(events(order)).containsExactly("ORDER_CREATED", "ORDER_PAID", "ORDER_DELIVERED");
        assertThat(payments(order)).containsExactly("PAID");
        assertThat(jdbc.queryForObject("select provider from payments where order_id = ?", String.class, order))
                .isNull();
    }

    @Test
    void cancellingAnUnpaidOrderReturnsTheStock() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        assertThat(stock(mouse)).isEqualTo(8);

        cancel(customer, order).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        cancel(customer, order).andExpect(status().isConflict());

        assertThat(stock(mouse)).isEqualTo(10);
        assertThat(stock(cable)).isEqualTo(10);
        assertThat(payments(order)).isEmpty();
    }

    @Test
    void cancellingAPaidOrderAlsoNeedsARefund() throws Exception {
        Long order = paidOrder();

        cancel(customer, order).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.shipment.status").value("CANCELLED"));

        assertThat(stock(mouse)).isEqualTo(10);
        assertThat(payments(order)).containsExactly("REFUND_REQUIRED");
    }

    @Test
    void adminsSeeAllOrders() throws Exception {
        Long bank = newOrder(PaymentMethod.BANK_TRANSFER);
        Long cod = newOrder(PaymentMethod.COD);

        mvc.perform(get("/admin/orders?size=2").header(HttpHeaders.AUTHORIZATION, bearer(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].order.id").value(cod))
                .andExpect(jsonPath("$.items[0].customerEmail").value(customer.getEmail()))
                .andExpect(jsonPath("$.items[0].order.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].order.shipment.status").value("PREPARING"))
                .andExpect(jsonPath("$.items[1].order.id").value(bank))
                .andExpect(jsonPath("$.items[1].order.shipment").isEmpty());

        mvc.perform(get("/admin/orders").header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyTheOwnerOrAnAdminCanCancel() throws Exception {
        Long order = newOrder(PaymentMethod.COD);

        cancel(newCustomer(), order).andExpect(status().isNotFound());
        assertThat(stock(mouse)).isEqualTo(8);

        admin(order, "cancel").andExpect(status().isOk());
        assertThat(stock(mouse)).isEqualTo(10);
    }

    @Test
    void shippedOrdersCannotBeCancelled() throws Exception {
        Long order = paidOrder();
        admin(order, "ship");

        cancel(customer, order).andExpect(status().isConflict());
        admin(order, "cancel").andExpect(status().isConflict());

        assertThat(stock(mouse)).isEqualTo(8);
        assertThat(payments(order)).containsExactly("PAID");
    }

    @ParameterizedTest
    @EnumSource(PaymentMethod.class)
    void returnedGoodsGoBackToStockOnlyWhenTheyArrive(PaymentMethod method) throws Exception {
        Long order = method == PaymentMethod.COD ? newOrder(method) : paidOrder();
        admin(order, "ship");
        admin(order, "delivery-failed").andExpect(status().isOk())
                .andExpect(jsonPath("$.shipment.status").value("RETURNING"));
        cancel(customer, order).andExpect(status().isConflict());
        assertThat(stock(mouse)).isEqualTo(8);

        returned(order, item(mouse, 1), item(cable, 0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.shipment.status").value("RETURNED"));
        returned(order, item(mouse, 1), item(cable, 0)).andExpect(status().isConflict());

        assertThat(stock(mouse)).isEqualTo(9);
        assertThat(stock(cable)).isEqualTo(9);
        assertThat(payments(order))
                .isEqualTo(method == PaymentMethod.COD ? List.of() : List.of("REFUND_REQUIRED"));
        assertThat(events(order)).doesNotContain("ORDER_DELIVERED");
    }

    @Test
    void everyReturnedProductMustBeCheckedOnce() throws Exception {
        Long order = paidOrder();
        admin(order, "ship");
        admin(order, "delivery-failed");

        returned(order, item(mouse, 2)).andExpect(status().isBadRequest());
        returned(order, item(mouse, 2), item(999_999L, 1)).andExpect(status().isBadRequest());
        returned(order, item(mouse, 1), item(mouse, 1), item(cable, 1)).andExpect(status().isBadRequest());
        returned(order, item(mouse, 3), item(cable, 1)).andExpect(status().isBadRequest());
        returned(order, item(mouse, -1), item(cable, 1)).andExpect(status().isBadRequest());
        returned(order).andExpect(status().isBadRequest());

        assertThat(shipments(order)).containsExactly("RETURNING");
        assertThat(stock(mouse)).isEqualTo(8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"delivered", "delivery-failed"})
    void stepsCannotBeSkipped(String action) throws Exception {
        Long order = paidOrder();

        admin(order, action).andExpect(status().isConflict());
        returned(order, item(mouse, 2), item(cable, 1)).andExpect(status().isConflict());
        admin(999_999L, action).andExpect(status().isNotFound());
        mvc.perform(post("/admin/orders/" + order + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))).andExpect(status().isForbidden());

        assertThat(shipments(order)).containsExactly("PREPARING");
    }

    @Test
    void cancellingAndShippingAtTheSameMomentHasOneWinner() throws Exception {
        List<Long> orders = new ArrayList<>();
        List<Callable<?>> tasks = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            createCustomerAndProducts();
            Long userId = customer.getId();
            Long order = newOrder(PaymentMethod.COD);
            orders.add(order);
            tasks.add(() -> orderService.cancelMyOrder(userId, order));
            tasks.add(() -> shipmentService.ship(order));
        }

        assertThat(runTogether(tasks)).hasSize(30).allMatch(ResponseStatusException.class::isInstance);

        for (Long order : orders) {
            boolean shipped = shipments(order).equals(List.of("SHIPPING"));
            assertThat(orderStatus(order)).isEqualTo(shipped ? "PENDING" : "CANCELLED");
            assertThat(jdbc.queryForObject("""
                    select sum(p.stock) from products p join order_items i on i.product_id = p.id
                    where i.order_id = ?""", Integer.class, order)).isEqualTo(shipped ? 17 : 20);
        }
    }

    @Test
    void clickingReturnedTwentyTimesAddsTheStockOnce() throws Exception {
        Long order = paidOrder();
        admin(order, "ship");
        admin(order, "delivery-failed");
        Callable<?> click = () -> returned(order, item(mouse, 2), item(cable, 1));

        assertThat(runTogether(Collections.nCopies(20, click))).isEmpty();

        assertThat(stock(mouse)).isEqualTo(10);
        assertThat(stock(cable)).isEqualTo(10);
    }

    @Test
    void theSimulatorDeliversStepByStep() {
        Long order = newOrder(PaymentMethod.COD);
        ShipmentSimulatorJob simulator = simulator(0);

        simulator.moveShipments();
        assertThat(shipments(order)).containsExactly("PREPARING");

        jdbc.update("update shipments set created_at = now() - interval '2 hours' where order_id = ?", order);
        simulator.moveShipments();
        simulator.moveShipments();
        assertThat(shipments(order)).containsExactly("SHIPPING");

        jdbc.update("update shipments set shipped_at = now() - interval '2 hours' where order_id = ?", order);
        simulator.moveShipments();
        assertThat(shipments(order)).containsExactly("DELIVERED");
        assertThat(orderStatus(order)).isEqualTo("PAID");
    }

    @Test
    void aFailedSimulatedDeliveryWaitsForAnAdmin() throws Exception {
        Long order = paidOrder();
        admin(order, "ship");
        jdbc.update("update shipments set shipped_at = now() - interval '2 hours' where order_id = ?", order);

        simulator(1).moveShipments();
        simulator(1).moveShipments();

        assertThat(shipments(order)).containsExactly("RETURNING");
        assertThat(stock(mouse)).isEqualTo(8);
    }

    private ShipmentSimulatorJob simulator(double failureRate) {
        return new ShipmentSimulatorJob(shipmentRepository, shipmentService, Duration.ofHours(1), failureRate);
    }

    // Two mice and one cable.
    private Long newOrder(PaymentMethod method) {
        cartService.setItem(customer.getId(), mouse, 2);
        cartService.setItem(customer.getId(), cable, 1);
        return orderService.placeOrder(customer.getId(), UUID.randomUUID(), method, RECIPIENT).id();
    }

    private Long paidOrder() throws Exception {
        Long order = newOrder(PaymentMethod.BANK_TRANSFER);
        pay(order);
        return order;
    }

    private void pay(Long order) throws Exception {
        mvc.perform(post("/simulator/transfers").header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\": %d, \"amount\": 3000}".formatted(order))).andExpect(status().isOk());
    }

    private ResultActions cancel(User user, Long order) throws Exception {
        return mvc.perform(post("/orders/" + order + "/cancel").header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions admin(Long order, String action) throws Exception {
        return mvc.perform(post("/admin/orders/" + order + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin())));
    }

    private ResultActions returned(Long order, String... items) throws Exception {
        return mvc.perform(post("/admin/orders/" + order + "/returned")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\": [%s]}".formatted(String.join(",", items))));
    }

    private static String item(Long product, int good) {
        return "{\"productId\": %d, \"goodQuantity\": %d}".formatted(product, good);
    }

    private int stock(Long product) {
        return jdbc.queryForObject("select stock from products where id = ?", Integer.class, product);
    }

    private String orderStatus(Long order) {
        return jdbc.queryForObject("select status from orders where id = ?", String.class, order);
    }

    private List<String> shipments(Long order) {
        return jdbc.queryForList("select status from shipments where order_id = ?", String.class, order);
    }

    private List<String> payments(Long order) {
        return jdbc.queryForList("select status from payments where order_id = ?", String.class, order);
    }

    private List<String> events(Long order) {
        return jdbc.queryForList("select type from outbox_events where order_id = ? order by id", String.class, order);
    }
}
