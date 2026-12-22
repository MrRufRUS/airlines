package ru.tsyplakov.airlines.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.tsyplakov.airlines.domain.Flight;

public interface FlightRepository extends JpaRepository<Flight, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Flight f where f.id = :id")
    Optional<Flight> findByIdForUpdate(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query(
            value =
                    """
                    UPDATE flights
                    SET booked_seats = booked_seats + 1,
                        version = version + 1
                    WHERE id = :id
                      AND booked_seats < capacity
                      AND departure_time > clock_timestamp()
                          + (:minLeadMinutes * INTERVAL '1 minute')
                    """,
            nativeQuery = true)
    int reserveSeatAtomically(@Param("id") Long id, @Param("minLeadMinutes") int minLeadMinutes);
}
