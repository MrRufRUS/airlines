package ru.tsyplakov.airlines.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import ru.tsyplakov.airlines.events.BookingPurchased;

@Configuration
public class KafkaConfig {
    @Bean
    NewTopic bookingEvents() {
        return TopicBuilder.name(BookingPurchased.TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic bookingEventsDlt() {
        return TopicBuilder.name(BookingPurchased.DLT).partitions(3).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> kafka) {
        var recoverer =
                new DeadLetterPublishingRecoverer(
                        kafka,
                        (record, ex) ->
                                new TopicPartition(BookingPurchased.DLT, record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        // Initial delivery plus two retries gives three attempts in total.
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2));
    }
}
