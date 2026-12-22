package ru.tsyplakov.airlines.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.tsyplakov.airlines.domain.Booking;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Override
    @EntityGraph(attributePaths = {"user", "flight"})
    Page<Booking> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"user", "flight"})
    Optional<Booking> findById(Long id);

    @EntityGraph(attributePaths = {"user", "flight"})
    Page<Booking> findAllByUser_Id(Long userId, Pageable pageable);
}
