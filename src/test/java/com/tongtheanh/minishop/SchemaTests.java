package com.tongtheanh.minishop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tongtheanh.minishop.event.EventType;
import com.tongtheanh.minishop.event.OutboxEvent;
import com.tongtheanh.minishop.event.ProcessedEvent;
import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.payment.Payment;
import com.tongtheanh.minishop.payment.PaymentProvider;
import com.tongtheanh.minishop.payment.PaymentStatus;
import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.shipment.Shipment;
import com.tongtheanh.minishop.shipment.ShipmentStatus;
import com.tongtheanh.minishop.support.IntegrationTest;
import com.tongtheanh.minishop.user.User;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

class SchemaTests extends IntegrationTest {

    @Autowired
    private EntityManager em;

    @Test
    @Transactional
    void savesAndReadsEveryEntity() {
        User user = new User("an@example.com", "not-a-real-hash", "An");
        Product shirt = new Product("Shirt", 200_000, 10);
        Product hat = new Product("Hat", 50_000, 10);
        em.persist(user);
        em.persist(shirt);
        em.persist(hat);
        Order order = new Order(user, UUID.randomUUID(), PaymentMethod.BANK_TRANSFER, RECIPIENT, Instant.now().plusSeconds(900));
        order.addItem(shirt, 2);
        order.addItem(hat, 1);
        em.persist(order);
        Payment payment = new Payment(order, PaymentProvider.SIMULATOR, "GD-entity", 450_000, PaymentStatus.PAID);
        em.persist(payment);
        Shipment shipment = new Shipment(order);
        em.persist(shipment);
        OutboxEvent event = new OutboxEvent(order, EventType.ORDER_CREATED, "{\"orderId\": 1}");
        em.persist(event);
        ProcessedEvent processed = new ProcessedEvent("email", 1);
        em.persist(processed);
        em.flush();
        em.clear();

        Order savedOrder = em.find(Order.class, order.getId());
        assertThat(savedOrder.getTotalAmount()).isEqualTo(450_000);
        assertThat(savedOrder.getItems()).hasSize(2);
        assertThat(savedOrder.getUser().getEmail()).isEqualTo("an@example.com");
        assertThat(em.find(Product.class, shirt.getId()).getStock()).isEqualTo(10);
        assertThat(savedOrder.getRecipient()).isEqualTo(RECIPIENT);
        assertThat(em.find(Shipment.class, shipment.getId()).getStatus()).isEqualTo(ShipmentStatus.PREPARING);
        assertThat(em.find(Payment.class, payment.getId()).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(em.find(OutboxEvent.class, event.getId()).getPayload()).isEqualTo("{\"orderId\": 1}");
        assertThat(em.find(ProcessedEvent.class, processed.getId())).isNotNull();
    }

    @Test
    void emailMustBeLowercaseAndUnique() {
        newUser("same@example.com");

        assertThatThrownBy(() -> newUser("same@example.com")).isInstanceOf(DuplicateKeyException.class);
        assertThatThrownBy(() -> newUser("Same@example.com")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void stockCannotGoBelowZero() {
        long id = insert("insert into products (name, price, stock) values ('Pen', 5000, 1) returning id");

        assertThatThrownBy(() -> jdbc.update("update products set stock = stock - 2 where id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void idempotencyKeyIsUniquePerUser() {
        long first = newUser("key1@example.com");
        long second = newUser("key2@example.com");
        UUID key = UUID.randomUUID();
        newOrder(first, key);
        newOrder(second, key);

        assertThatThrownBy(() -> newOrder(first, key)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void orderHasOnePaidPaymentButKeepsExtraMoney() {
        long orderId = newOrder(newUser("payer@example.com"), UUID.randomUUID());
        newPayment(orderId, "GD01", "PAID");
        newPayment(orderId, "GD02", "REFUND_REQUIRED");
        newPayment(orderId, "GD03", "REFUND_REQUIRED");
        newPayment(null, "GD04", "REFUND_REQUIRED");

        assertThatThrownBy(() -> newPayment(orderId, "GD05", "PAID")).isInstanceOf(DuplicateKeyException.class);
        assertThatThrownBy(() -> newPayment(orderId, "GD02", "REFUND_REQUIRED"))
                .isInstanceOf(DuplicateKeyException.class);
        assertThatThrownBy(() -> newPayment(null, "GD06", "PAID"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyCodOrdersHaveNoExpiryTime() {
        String sql = """
                insert into orders (user_id, total_amount, idempotency_key, payment_method, expires_at,
                                    recipient_name, recipient_phone, recipient_address)
                values (?, 1000, gen_random_uuid(), ?, null, 'An', '0901234567', 'Ha Noi')""";
        long user = newUser("cod@example.com");

        assertThat(jdbc.update(sql, user, "COD")).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update(sql, user, "BANK_TRANSFER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void eachConsumerProcessesAnEventOnce() {
        String sql = "insert into processed_events (consumer, event_id) values (?, ?)";
        jdbc.update(sql, "email", 1000);
        jdbc.update(sql, "sold-count", 1000);

        assertThatThrownBy(() -> jdbc.update(sql, "email", 1000)).isInstanceOf(DuplicateKeyException.class);
    }

    private long newUser(String email) {
        return insert("insert into users (email, hashed_password, full_name) values (?, 'x', 'Test') returning id", email);
    }

    private long newOrder(long userId, UUID key) {
        return insert("""
                insert into orders (user_id, total_amount, idempotency_key, expires_at,
                                    recipient_name, recipient_phone, recipient_address)
                values (?, 200000, ?, now() + interval '15 minutes', 'An', '0901234567', 'Ha Noi') returning id""", userId, key);
    }

    private long newPayment(Long orderId, String transactionId, String status) {
        return insert("""
                insert into payments (order_id, provider, transaction_id, amount, status)
                values (?, 'SIMULATOR', ?, 200000, ?) returning id""", orderId, transactionId, status);
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
