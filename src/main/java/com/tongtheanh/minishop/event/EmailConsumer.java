package com.tongtheanh.minishop.event;

import com.tongtheanh.minishop.order.Order;
import com.tongtheanh.minishop.order.OrderRepository;
import com.tongtheanh.minishop.order.PaymentMethod;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class EmailConsumer {

    static final String GROUP = "email";

    private final ProcessedEventRepository processedEventRepository;
    private final OrderRepository orderRepository;
    private final JavaMailSender mailSender;
    private final JsonMapper json;
    private final String from;

    public EmailConsumer(ProcessedEventRepository processedEventRepository, OrderRepository orderRepository,
                         JavaMailSender mailSender, JsonMapper json, @Value("${app.mail-from}") String from) {
        this.processedEventRepository = processedEventRepository;
        this.orderRepository = orderRepository;
        this.mailSender = mailSender;
        this.json = json;
        this.from = from;
    }

    // An email cannot be rolled back, so it is sent first and marked after.
    // A crash in between can send it twice, which is better than never.
    @KafkaListener(topics = KafkaConfig.TOPIC, groupId = GROUP)
    public void handle(String message) {
        OrderEvent event = json.readValue(message, OrderEvent.class);
        if (processedEventRepository.existsById(new ProcessedEvent.Key(GROUP, event.id()))) {
            return;
        }
        Order order = orderRepository.findWithUserById(event.order().orderId()).orElseThrow();
        // Cash is paid at the door, so the "delivered" email is enough.
        if (event.type() != EventType.ORDER_PAID || order.getPaymentMethod() != PaymentMethod.COD) {
            mailSender.send(createEmail(event.type(), order));
        }
        processedEventRepository.insertOnce(GROUP, event.id());
    }

    private SimpleMailMessage createEmail(EventType type, Order order) {
        String subject = switch (type) {
            case ORDER_CREATED -> "We received your order #%d";
            case ORDER_PAID -> "We received the payment for your order #%d";
            case ORDER_DELIVERED -> "Your order #%d was delivered";
        };
        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(from);
        email.setTo(order.getUser().getEmail());
        email.setSubject(subject.formatted(order.getId()));
        email.setText("""
                Hello %s,

                %s.
                Total: %s VND

                Mini Shop""".formatted(order.getUser().getFullName(), subject.formatted(order.getId()),
                String.format(Locale.US, "%,d", order.getTotalAmount())));
        return email;
    }
}
