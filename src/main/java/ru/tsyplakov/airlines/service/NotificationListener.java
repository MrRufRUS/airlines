package ru.tsyplakov.airlines.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.tsyplakov.airlines.events.BookingPurchased;
import ru.tsyplakov.airlines.repository.NotificationRepository;

@Component
public class NotificationListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);
    private final NotificationRepository notifications;
    private final boolean simulateFailure;

    public NotificationListener(
            NotificationRepository notifications,
            @Value("${app.notifications.simulate-failure:false}") boolean simulateFailure) {
        this.notifications = notifications;
        this.simulateFailure = simulateFailure;
    }

    @KafkaListener(topics = BookingPurchased.TOPIC)
    @Transactional
    public void onPurchase(BookingPurchased event) {
        if (simulateFailure && event.buyerEmail().endsWith("@fail.test")) {
            log.warn("Simulated notification failure for event {}", event.eventId());
            throw new IllegalStateException("Simulated notification failure");
        }
        int inserted =
                notifications.insertOnce(
                        event.eventId(),
                        event.buyerEmail(),
                        "Booking " + event.bookingId() + " created for flight " + event.flightId());
        if (inserted == 0) {
            log.info("Duplicate event {}, skipping notification", event.eventId());
        }
    }
}
