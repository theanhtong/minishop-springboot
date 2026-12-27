package com.tongtheanh.minishop.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.cart.CartService;
import com.tongtheanh.minishop.order.OrderService;
import com.tongtheanh.minishop.order.PaymentMethod;
import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import com.tongtheanh.minishop.product.ProductService;
import com.tongtheanh.minishop.shipment.ShipmentService;
import com.tongtheanh.minishop.support.IntegrationTest;
import com.tongtheanh.minishop.user.User;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.kafka.KafkaContainer;

@Import(EventTests.KafkaTestConfig.class)
@TestPropertySource(properties = {
        "spring.kafka.admin.auto-create=true",
        "spring.kafka.listener.auto-startup=true",
        "app.consumer.max-retries=2",
        "app.consumer.retry-delay=50ms",
        "spring.kafka.producer.properties.max.block.ms=1000",
        "spring.kafka.producer.properties.request.timeout.ms=1000",
        "spring.kafka.producer.properties.delivery.timeout.ms=2000"
})
class EventTests extends IntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(20);

    @TestConfiguration(proxyBeanMethods = false)
    static class KafkaTestConfig {

        @Bean
        @ServiceConnection
        KafkaContainer kafka() {
            return new KafkaContainer("apache/kafka-native:4.4.0");
        }
    }

    @Autowired
    private KafkaContainer kafkaContainer;
    @Autowired
    private KafkaTemplate<String, String> kafka;
    @Autowired
    private ConsumerFactory<String, String> consumerFactory;
    @Autowired
    private MeterRegistry metrics;
    @Autowired
    private OutboxJob outboxJob;
    @Autowired
    private SoldCountConsumer soldCountConsumer;
    @Autowired
    private OrderService orderService;
    @Autowired
    private ShipmentService shipmentService;
    @Autowired
    private CartService cartService;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductService productService;
    @MockitoBean
    private JavaMailSender mailSender;

    private User customer;
    private Long mouse;

    @BeforeEach
    void createCustomerAndProduct() {
        customer = newCustomer();
        mouse = productRepository.save(new Product("Mouse", 1000, 100)).getId();
    }

    @Test
    void aDeliveredOrderIsCountedAndTheCustomerGetsEmails() {
        productService.getProduct(mouse); // fills the cache
        Long order = deliveredOrder();

        outboxJob.sendEvents();

        assertThat(unsent(order)).isZero();
        verify(mailSender, timeout(20_000)).send(email("Your order #" + order + " was delivered"));
        verify(mailSender).send(email("We received your order #" + order));
        // COD: no email about the payment
        verify(mailSender, never()).send(email("We received the payment for your order #" + order));
        await().atMost(WAIT).untilAsserted(() ->
                assertThat(productService.getProduct(mouse).soldCount()).isEqualTo(2));
    }

    @Test
    void adminsSeeHowFarEachEventIs() throws Exception {
        Long order = deliveredOrder();
        assertThat(metrics.get("minishop.outbox.waiting").gauge().value()).isEqualTo(3);
        getEvents().andExpect(jsonPath("$.waiting").value(3))
                .andExpect(jsonPath("$.events.items[0].type").value("ORDER_DELIVERED"))
                .andExpect(jsonPath("$.events.items[0].orderId").value(order))
                .andExpect(jsonPath("$.events.items[0].sentAt").value(nullValue()))
                .andExpect(jsonPath("$.events.items[0].handledBy").isEmpty());

        outboxJob.sendEvents();

        await().atMost(WAIT).untilAsserted(() -> getEvents()
                .andExpect(jsonPath("$.waiting").value(0))
                .andExpect(jsonPath("$.events.items[0].sentAt").value(notNullValue()))
                .andExpect(jsonPath("$.events.items[0].handledBy.email").exists())
                .andExpect(jsonPath("$.events.items[0].handledBy['sold-count']").exists())
                // Only delivered orders are counted.
                .andExpect(jsonPath("$.events.items[2].type").value("ORDER_CREATED"))
                .andExpect(jsonPath("$.events.items[2].handledBy['sold-count']").doesNotExist()));
    }

    @Test
    void anOrderThatIsNotDeliveredIsNotCounted() {
        Long order = newOrder();

        outboxJob.sendEvents();

        verify(mailSender, timeout(20_000)).send(email("We received your order #" + order));
        assertThat(soldCount()).isZero();
    }

    @Test
    void aDuplicateEventIsHandledOnce() {
        Long order = deliveredOrder();
        outboxJob.sendEvents();
        await().atMost(WAIT).untilAsserted(() -> assertThat(soldCount()).isEqualTo(2));

        // As if the app stopped before it could save sent_at
        jdbc.update("update outbox_events set sent_at = null where order_id = ?", order);
        outboxJob.sendEvents();
        assertThat(unsent(order)).isZero();

        waitUntilEverythingIsHandled();
        assertThat(soldCount()).isEqualTo(2);
        verify(mailSender, times(1)).send(email("Your order #" + order + " was delivered"));
        verify(mailSender, times(1)).send(email("We received your order #" + order));
    }

    @Test
    void theSameEventAtTheSameMomentIsCountedOnce() throws Exception {
        String message = """
                {"id": 1000000001, "type": "ORDER_DELIVERED",
                 "order": {"orderId": 1, "userId": 1, "totalAmount": 1, "items": [{"productId": %d, "quantity": 2}]}}"""
                .formatted(mouse);
        Callable<?> handle = () -> {
            soldCountConsumer.handle(message);
            return null;
        };

        assertThat(runTogether(new ArrayList<>(Collections.nCopies(10, handle)))).isEmpty();

        assertThat(soldCount()).isEqualTo(2);
    }

    @Test
    void ordersWorkWhileKafkaIsDownAndTheEventsAreSentLater() {
        Long order;
        kafkaContainer.getDockerClient().pauseContainerCmd(kafkaContainer.getContainerId()).exec();
        try {
            order = deliveredOrder();
            outboxJob.sendEvents();
            assertThat(unsent(order)).isEqualTo(3);
            assertThat(soldCount()).isZero();
        } finally {
            kafkaContainer.getDockerClient().unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
        }

        await().atMost(WAIT).untilAsserted(() -> {
            outboxJob.sendEvents();
            assertThat(unsent(order)).isZero();
        });
        await().atMost(WAIT).untilAsserted(() -> assertThat(soldCount()).isEqualTo(2));
    }

    @Test
    void aFailedEmailIsTriedAgain() {
        doThrow(new MailSendException("mail server is down")).doNothing()
                .when(mailSender).send(any(SimpleMailMessage.class));
        Long order = newOrder();

        outboxJob.sendEvents();

        verify(mailSender, timeout(20_000).times(2)).send(email("We received your order #" + order));
    }

    @Test
    void aMessageThatKeepsFailingMovesAwayAndDoesNotBlockTheOthers() {
        Long badOrder = newOrder();
        doThrow(new MailSendException("bad address")).when(mailSender).send(email("We received your order #" + badOrder));
        try (Consumer<String, String> deadLetters = consumerFactory.createConsumer("test-" + UUID.randomUUID(), "")) {
            deadLetters.subscribe(List.of(KafkaConfig.DEAD_LETTER_TOPIC));
            kafka.send(KafkaConfig.TOPIC, badOrder.toString(), "not json").join();
            Long goodOrder = newOrder();
            outboxJob.sendEvents();

            List<String> moved = new ArrayList<>();
            await().atMost(WAIT).untilAsserted(() -> {
                for (ConsumerRecord<String, String> message : deadLetters.poll(Duration.ofMillis(200))) {
                    if (badOrder.toString().equals(message.key())) {
                        moved.add(message.value());
                    }
                }
                // "not json" fails in both consumers, the email only in one.
                assertThat(moved).hasSize(3);
            });
            assertThat(moved.stream().filter("not json"::equals)).hasSize(2);
            verify(mailSender, times(3)).send(email("We received your order #" + badOrder));
            verify(mailSender, timeout(20_000)).send(email("We received your order #" + goodOrder));
        }
    }

    // A later event with the same partitions is handled only after all earlier ones.
    private void waitUntilEverythingIsHandled() {
        String marker = "marker-" + UUID.randomUUID();
        for (int partition = 0; partition < 3; partition++) {
            kafka.send(KafkaConfig.TOPIC, partition, marker, marker).join();
        }
        try (Consumer<String, String> deadLetters = consumerFactory.createConsumer("test-" + UUID.randomUUID(), "")) {
            deadLetters.subscribe(List.of(KafkaConfig.DEAD_LETTER_TOPIC));
            List<String> seen = new ArrayList<>();
            await().atMost(WAIT).untilAsserted(() -> {
                deadLetters.poll(Duration.ofMillis(200)).forEach(message -> {
                    if (marker.equals(message.value())) {
                        seen.add(message.value());
                    }
                });
                assertThat(seen).hasSize(6);
            });
        }
    }

    private ResultActions getEvents() throws Exception {
        return mvc.perform(get("/admin/events").header(HttpHeaders.AUTHORIZATION, bearer(admin())))
                .andExpect(status().isOk());
    }

    private Long newOrder() {
        cartService.setItem(customer.getId(), mouse, 2);
        return orderService.placeOrder(customer.getId(), UUID.randomUUID(), PaymentMethod.COD, RECIPIENT).id();
    }

    private Long deliveredOrder() {
        Long order = newOrder();
        shipmentService.ship(order);
        shipmentService.deliver(order);
        return order;
    }

    private SimpleMailMessage email(String subject) {
        return argThat((SimpleMailMessage message) -> message != null && subject.equals(message.getSubject())
                && customer.getEmail().equals(message.getTo()[0]));
    }

    private long unsent(Long order) {
        return jdbc.queryForObject("select count(*) from outbox_events where order_id = ? and sent_at is null",
                Long.class, order);
    }

    private long soldCount() {
        return jdbc.queryForObject("select sold_count from products where id = ?", Long.class, mouse);
    }
}
