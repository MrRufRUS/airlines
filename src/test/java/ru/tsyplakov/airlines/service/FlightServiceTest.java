package ru.tsyplakov.airlines.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.tsyplakov.airlines.dto.flight.FlightCreateRequest;
import ru.tsyplakov.airlines.exception.InvalidFlightScheduleException;
import ru.tsyplakov.airlines.mapper.FlightMapper;
import ru.tsyplakov.airlines.repository.FlightRepository;

@ExtendWith(MockitoExtension.class)
class FlightServiceTest {

    @Mock private FlightRepository flightRepository;

    @Test
    void rejectsFlightWhenArrivalPrecedesDeparture() {
        var service = new FlightService(flightRepository, new FlightMapper());
        Instant departure = Instant.now().plus(1, ChronoUnit.DAYS);
        var request =
                new FlightCreateRequest(
                        "SU12",
                        "UUEE",
                        "ULLI",
                        departure,
                        departure.minus(1, ChronoUnit.HOURS),
                        180);

        assertThrows(InvalidFlightScheduleException.class, () -> service.create(request));

        verifyNoInteractions(flightRepository);
    }
}
