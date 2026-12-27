package com.tongtheanh.minishop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.cart.CartService;
import com.tongtheanh.minishop.order.dto.OrderResponse;
import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import com.tongtheanh.minishop.support.IntegrationTest;
import com.tongtheanh.minishop.user.User;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

class OrderTests extends IntegrationTest {

    private static final String BODY = """
            {"paymentMethod": "BANK_TRANSFER",
             "recipient": {"name": "An", "phone": "0901234567", "address": "Ha Noi"}}""";

    @Autowired
    private OrderService orderService;
    @Autowired
    private CartService cartService;
    @Autowired
    private ProductRepository productRepository;

    private User customer;

    @BeforeEach
    void createCustomer() {
        customer = newCustomer();
    }

    @Test
    void placesAnOrderFromTheCart() throws Exception {
        Long mouse = newProduct(250_000, 10);
        Long cable = newProduct(120_000, 5);
        addToCart(customer, mouse, 2);
        addToCart(customer, cable, 1);

        placeOrder(UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalAmount").value(620_000))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].productId").value(mouse))
                .andExpect(jsonPath("$.items[0].subtotal").value(500_000))
                .andExpect(jsonPath("$.recipient.address").value("Ha Noi"));

        assertThat(stock(mouse)).isEqualTo(8);
        assertThat(stock(cable)).isEqualTo(4);
        assertThat(cartService.getQuantities(customer.getId())).isEmpty();
    }

    @Test
    void expiresFifteenMinutesAfterTheOrder() {
        addToCart(customer, newProduct(1000, 1), 1);

        OrderResponse order = orderService.placeOrder(customer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT);

        assertThat(Duration.between(order.createdAt(), order.expiresAt()))
                .isCloseTo(Duration.ofMinutes(15), Duration.ofSeconds(5));
    }

    @Test
    void savesOneEventWithTheOrder() {
        Long mouse = newProduct(250_000, 10);
        addToCart(customer, mouse, 2);

        OrderResponse order = orderService.placeOrder(customer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT);

        Map<String, Object> event = jdbc.queryForMap("""
                select type, sent_at, (payload ->> 'orderId')::bigint as order_id,
                       (payload ->> 'userId')::bigint as user_id,
                       (payload #>> '{items,0,productId}')::bigint as product_id,
                       (payload #>> '{items,0,quantity}')::int as quantity
                from outbox_events where order_id = ?""", order.id());
        assertThat(event).containsEntry("type", "ORDER_CREATED").containsEntry("sent_at", null)
                .containsEntry("order_id", order.id()).containsEntry("user_id", customer.getId())
                .containsEntry("product_id", mouse).containsEntry("quantity", 2);
    }

    @Test
    void keepsThePriceFromTheTimeOfTheOrder() throws Exception {
        Long mouse = newProduct(250_000, 10);
        addToCart(customer, mouse, 1);
        OrderResponse order = orderService.placeOrder(customer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT);

        jdbc.update("update products set price = 999000 where id = ?", mouse);

        getOrder(customer, order.id())
                .andExpect(jsonPath("$.totalAmount").value(250_000))
                .andExpect(jsonPath("$.items[0].unitPrice").value(250_000));
    }

    @Test
    void refreshesTheCachedStock() throws Exception {
        Long mouse = newProduct(250_000, 10);
        mvc.perform(get("/products/" + mouse)).andExpect(jsonPath("$.stock").value(10));
        addToCart(customer, mouse, 3);

        placeOrder(UUID.randomUUID()).andExpect(status().isCreated());

        mvc.perform(get("/products/" + mouse)).andExpect(jsonPath("$.stock").value(7));
    }

    @Test
    void changesNothingWhenOneProductIsMissing() throws Exception {
        Long mouse = newProduct(250_000, 10);
        Long soldOut = newProduct(550_000, 0);
        addToCart(customer, mouse, 2);
        addToCart(customer, soldOut, 1);

        placeOrder(UUID.randomUUID())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("Not enough stock")));

        assertThat(stock(mouse)).isEqualTo(10);
        assertThat(countOrders(customer)).isZero();
        assertThat(cartService.getQuantities(customer.getId())).hasSize(2);
    }

    @Test
    void rejectsAnEmptyCart() throws Exception {
        placeOrder(UUID.randomUUID()).andExpect(status().isBadRequest());
    }

    @Test
    void needsLoginAValidKeyAndAValidBody() throws Exception {
        mvc.perform(post("/orders").header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/orders").header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/orders").header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .header("Idempotency-Key", "not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/orders").header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"recipient": {"name": " ", "phone": "123", "address": "Ha Noi"}}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.paymentMethod").exists())
                .andExpect(jsonPath("$.errors['recipient.name']").exists())
                .andExpect(jsonPath("$.errors['recipient.phone']").exists());
    }

    @Test
    void showsOnlyMyOrders() throws Exception {
        Long mouse = newProduct(1000, 10);
        addToCart(customer, mouse, 1);
        Long first = orderService.placeOrder(customer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT).id();
        addToCart(customer, mouse, 1);
        Long second = orderService.placeOrder(customer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT).id();
        User other = newCustomer();

        mvc.perform(get("/orders").header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[0].id").value(second))
                .andExpect(jsonPath("$.items[1].id").value(first));
        mvc.perform(get("/orders").header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(jsonPath("$.items").isEmpty());
        getOrder(customer, first).andExpect(status().isOk());
        getOrder(other, first).andExpect(status().isNotFound());
    }

    @Test
    void allowsThreeUnpaidOrders() throws Exception {
        Long mouse = newProduct(1000, 10);
        for (int i = 0; i < 3; i++) {
            addToCart(customer, mouse, 1);
            placeOrder(UUID.randomUUID()).andExpect(status().isCreated());
        }
        addToCart(customer, mouse, 1);

        placeOrder(UUID.randomUUID()).andExpect(status().isConflict());
        assertThat(stock(mouse)).isEqualTo(7);

        jdbc.update("update orders set status = 'CANCELLED' where id = (select min(id) from orders where user_id = ?)",
                customer.getId());
        placeOrder(UUID.randomUUID()).andExpect(status().isCreated());
    }

    @Test
    void sameKeyReturnsTheSameOrder() {
        Long mouse = newProduct(1000, 10);
        UUID key = UUID.randomUUID();
        addToCart(customer, mouse, 1);

        OrderResponse first = orderService.placeOrder(customer.getId(), key, PaymentMethod.BANK_TRANSFER, RECIPIENT);
        addToCart(customer, mouse, 1);
        OrderResponse second = orderService.placeOrder(customer.getId(), key, PaymentMethod.BANK_TRANSFER, RECIPIENT);

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.items()).isEqualTo(first.items());
        assertThat(stock(mouse)).isEqualTo(9);
    }

    @Test
    void clickingTwentyTimesCreatesOneOrder() throws Exception {
        Long mouse = newProduct(1000, 100);
        UUID key = UUID.randomUUID();
        addToCart(customer, mouse, 1);
        List<Callable<?>> clicks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            clicks.add(() -> orderService.placeOrder(customer.getId(), key, PaymentMethod.BANK_TRANSFER, RECIPIENT));
        }

        assertThat(runTogether(clicks)).isEmpty();

        assertThat(countOrders(customer)).isEqualTo(1);
        assertThat(stock(mouse)).isEqualTo(99);
    }

    @Test
    void hundredPeopleBuyTheLastTen() throws Exception {
        Long laptop = newProduct(25_000_000, 10);
        List<Callable<?>> buyers = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            User buyer = newCustomer();
            addToCart(buyer, laptop, 1);
            buyers.add(() -> orderService.placeOrder(buyer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT));
        }

        List<Throwable> errors = runTogether(buyers);

        assertThat(errors).hasSize(90).allSatisfy(OrderTests::isConflict);
        assertThat(stock(laptop)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from order_items where product_id = ?", Integer.class, laptop))
                .isEqualTo(10);
    }

    @Test
    void ordersWithTheSameProductsDoNotDeadlock() throws Exception {
        Long a = newProduct(1000, 100);
        Long b = newProduct(1000, 100);
        List<Callable<?>> buyers = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            User buyer = newCustomer();
            addToCart(buyer, i % 2 == 0 ? a : b, 1);
            addToCart(buyer, i % 2 == 0 ? b : a, 1);
            buyers.add(() -> orderService.placeOrder(buyer.getId(), UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT));
        }

        assertThat(runTogether(buyers)).isEmpty();

        assertThat(stock(a)).isEqualTo(60);
        assertThat(stock(b)).isEqualTo(60);
    }

    private static void isConflict(Throwable error) {
        assertThat(error).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    private Long newProduct(long price, int stock) {
        return productRepository.save(new Product("Product", price, stock)).getId();
    }

    private void addToCart(User user, Long productId, int quantity) {
        cartService.setItem(user.getId(), productId, quantity);
    }

    private int stock(Long productId) {
        return jdbc.queryForObject("select stock from products where id = ?", Integer.class, productId);
    }

    private int countOrders(User user) {
        return jdbc.queryForObject("select count(*) from orders where user_id = ?", Integer.class, user.getId());
    }

    private ResultActions placeOrder(UUID key) throws Exception {
        return mvc.perform(post("/orders")
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY));
    }

    private ResultActions getOrder(User user, Long id) throws Exception {
        return mvc.perform(get("/orders/" + id).header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }
}
