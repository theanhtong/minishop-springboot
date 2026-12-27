package com.tongtheanh.minishop.event;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import tools.jackson.core.JacksonException;

@Configuration
public class KafkaConfig {

    public static final String TOPIC = "order-events";
    public static final String DEAD_LETTER_TOPIC = TOPIC + "-dlt";

    private static final int PARTITIONS = 3;

    @Bean
    NewTopic orderEvents() {
        return TopicBuilder.name(TOPIC).partitions(PARTITIONS).build();
    }

    @Bean
    NewTopic deadLetters() {
        return TopicBuilder.name(DEAD_LETTER_TOPIC).partitions(PARTITIONS).build();
    }

    // Grows while Kafka is down, and goes back to 0 when the events are sent.
    @Bean
    MeterBinder waitingEvents(OutboxEventRepository outboxEventRepository) {
        return registry -> Gauge.builder("minishop.outbox.waiting", outboxEventRepository,
                OutboxEventRepository::countBySentAtIsNull).register(registry);
    }

    // Retries with a longer wait each time, then moves the message away so it does not block the others.
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<String, String> kafka,
                                     @Value("${app.consumer.max-retries}") int maxRetries,
                                     @Value("${app.consumer.retry-delay}") Duration retryDelay) {
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(maxRetries);
        backOff.setInitialInterval(retryDelay.toMillis());
        backOff.setMultiplier(2);
        DefaultErrorHandler handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafka), backOff);
        // A message that cannot be read will not get better.
        handler.addNotRetryableExceptions(JacksonException.class);
        return handler;
    }
}
