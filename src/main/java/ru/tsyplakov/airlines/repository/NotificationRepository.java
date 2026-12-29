package ru.tsyplakov.airlines.repository;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.tsyplakov.airlines.domain.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findAllByRecipient(String recipient, Pageable pageable);

    @Modifying
    @Query(
            value =
                    """
            INSERT INTO notifications (event_id, recipient, text)
            VALUES (:eventId, :recipient, :text)
            ON CONFLICT (event_id) DO NOTHING
            """,
            nativeQuery = true)
    int insertOnce(
            @Param("eventId") UUID eventId,
            @Param("recipient") String recipient,
            @Param("text") String text);
}
