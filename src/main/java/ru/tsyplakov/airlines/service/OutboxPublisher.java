package ru.tsyplakov.airlines.service;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.tsyplakov.airlines.events.BookingPurchased;
import ru.tsyplakov.airlines.repository.OutboxRepository;

@Component
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final OutboxRepository outbox;
    private final KafkaTemplate<String, BookingPurchased> kafka;

    public OutboxPublisher(OutboxRepository outbox, KafkaTemplate<String, BookingPurchased> kafka) {
        this.outbox = outbox;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelay = 500)
    public void publishPending() {
        for (int i = 0; i < 100; i++) {
            var pending = outbox.claimNext();
            if (pending.isEmpty()) {
                return;
            }
            var event = pending.orElseThrow();
            try {
                kafka.send(BookingPurchased.TOPIC, event.flightId().toString(), event)
                        .get(12, TimeUnit.SECONDS);
                outbox.markSent(event.eventId());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted sending event {}", event.eventId(), ex);
                return;
            } catch (ExecutionException | TimeoutException | RuntimeException ex) {
                log.error(
                        "Failed to publish event {}, will retry from outbox", event.eventId(), ex);
                return;
            }
        }
    }
}
