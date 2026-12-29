package ru.tsyplakov.airlines.repository;

import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.tsyplakov.airlines.events.BookingPurchased;

@Repository
public class OutboxRepository {
    private final JdbcTemplate jdbc;

    public OutboxRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void enqueue(BookingPurchased event) {
        jdbc.update(
                """
                INSERT INTO outbox (event_id, booking_id, flight_id, buyer_email, occurred_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                event.eventId(),
                event.bookingId(),
                event.flightId(),
                event.buyerEmail(),
                Timestamp.from(event.occurredAt()));
    }

    public Optional<BookingPurchased> claimNext() {
        // Keep later events for the same flight behind its oldest pending event.
        return jdbc
                .query(
                        """
                WITH candidate AS (
                    SELECT o.id FROM outbox o
                    WHERE o.sent_at IS NULL AND o.available_at <= now()
                      AND NOT EXISTS (
                          SELECT 1 FROM outbox earlier
                          WHERE earlier.flight_id = o.flight_id
                            AND earlier.id < o.id AND earlier.sent_at IS NULL
                      )
                    ORDER BY o.id LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE outbox o SET available_at = now() + interval '15 seconds'
                FROM candidate WHERE o.id = candidate.id
                RETURNING o.event_id, o.booking_id, o.flight_id, o.buyer_email, o.occurred_at
                """,
                        (rs, row) ->
                                new BookingPurchased(
                                        rs.getObject("event_id", UUID.class),
                                        rs.getLong("booking_id"),
                                        rs.getLong("flight_id"),
                                        rs.getString("buyer_email"),
                                        rs.getTimestamp("occurred_at").toInstant()))
                .stream()
                .findFirst();
    }

    public void markSent(UUID eventId) {
        jdbc.update(
                "UPDATE outbox SET sent_at = now() WHERE event_id = ? AND sent_at IS NULL",
                eventId);
    }
}
