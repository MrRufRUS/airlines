package ru.tsyplakov.airlines.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tsyplakov.airlines.domain.Flight;
import ru.tsyplakov.airlines.dto.flight.FlightCreateRequest;
import ru.tsyplakov.airlines.dto.flight.FlightResponse;
import ru.tsyplakov.airlines.dto.flight.FlightUpdateRequest;
import ru.tsyplakov.airlines.exception.InvalidFlightScheduleException;
import ru.tsyplakov.airlines.exception.NotEnoughSeatsException;
import ru.tsyplakov.airlines.mapper.FlightMapper;
import ru.tsyplakov.airlines.repository.FlightRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;

@Service
public class FlightService extends BaseService<Flight, FlightResponse, FlightMapper> {

    public FlightService(FlightRepository flightRepository, FlightMapper flightMapper) {
        super(flightRepository, flightMapper);
    }

    @Override
    @Cacheable(cacheNames = "flights", key = "#id")
    @Transactional(readOnly = true)
    public FlightResponse getById(Long id) {
        return super.getById(id);
    }


    @Override
    @CacheEvict(cacheNames = "flights", key = "#id")
    @Transactional
    public void delete(Long id) {
        super.delete(id);
    }

    @Transactional
    public FlightResponse create(FlightCreateRequest request) {
        Flight flight = mapper.toEntity(request);
        validateSchedule(flight);
        return mapper.toResponse(repository.save(flight));
    }

    @CacheEvict(cacheNames = "flights", key = "#id")
    @Transactional
    public FlightResponse update(Long id, FlightUpdateRequest request) {
        Flight flight = findEntityById(id);
        if (request.capacity() != null && request.capacity() < flight.getBookedSeats()) {
            throw new NotEnoughSeatsException(
                    "Capacity cannot be lower than the number of bookings");
        }
        mapper.updateEntity(flight, request);
        validateSchedule(flight);
        return mapper.toResponse(flight);
    }

    private void validateSchedule(Flight flight) {
        if (!flight.getArrivalTime().isAfter(flight.getDepartureTime())) {
            throw new InvalidFlightScheduleException();
        }
    }
}
