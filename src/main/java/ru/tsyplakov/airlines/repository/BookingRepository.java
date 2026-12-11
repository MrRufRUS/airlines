package ru.tsyplakov.airlines.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tsyplakov.airlines.domain.Booking;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    long countByFlightId(Long flightId);
}