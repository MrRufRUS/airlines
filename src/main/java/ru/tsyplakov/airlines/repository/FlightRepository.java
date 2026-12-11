package ru.tsyplakov.airlines.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tsyplakov.airlines.domain.Flight;

public interface FlightRepository extends JpaRepository<Flight, Long> {}
