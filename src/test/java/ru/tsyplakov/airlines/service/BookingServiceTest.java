package ru.tsyplakov.airlines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.tsyplakov.airlines.config.BookingProperties;
import ru.tsyplakov.airlines.domain.Booking;
import ru.tsyplakov.airlines.domain.BookingStatus;
import ru.tsyplakov.airlines.domain.BookingStrategy;
import ru.tsyplakov.airlines.domain.Flight;
import ru.tsyplakov.airlines.domain.ServiceClass;
import ru.tsyplakov.airlines.domain.User;
import ru.tsyplakov.airlines.domain.UserRole;
import ru.tsyplakov.airlines.dto.booking.BookingCreateRequest;
import ru.tsyplakov.airlines.dto.booking.BookingUpdateRequest;
import ru.tsyplakov.airlines.exception.NotEnoughSeatsException;
import ru.tsyplakov.airlines.exception.TooLateBookingException;
import ru.tsyplakov.airlines.mapper.BookingMapper;
import ru.tsyplakov.airlines.repository.BookingRepository;
import ru.tsyplakov.airlines.repository.FlightRepository;
import ru.tsyplakov.airlines.repository.OutboxRepository;
import ru.tsyplakov.airlines.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final long USER_ID = 1L;
    private static final long FLIGHT_ID = 2L;
    private static final long BOOKING_ID = 3L;
    private static final BigDecimal PRICE = new BigDecimal("1000.00");

    @Mock private BookingRepository bookingRepository;
    @Mock private FlightRepository flightRepository;
    @Mock private UserRepository userRepository;
    @Mock private EntityManager entityManager;
    @Mock private OutboxRepository outbox;

    private BookingService service;
    private Flight flight;
    private User user;

    @BeforeEach
    void setUp() {
        service =
                new BookingService(
                        bookingRepository,
                        new BookingMapper(),
                        flightRepository,
                        userRepository,
                        new BookingProperties(30, BookingStrategy.PESSIMISTIC),
                        entityManager,
                        outbox);

        flight = flightDepartingAt(Instant.now().plus(1, ChronoUnit.DAYS));
        user = new User("TEST USER", "test@example.com", "test-hash", UserRole.PASSENGER);
    }

    @Test
    void createsPendingBookingAndIncreasesBookedSeats() {
        stubUserAndFlight(flight);
        when(bookingRepository.saveAndFlush(any(Booking.class)))
                .thenAnswer(invocation -> invocation.getArgument(0, Booking.class));

        var response = service.create(createRequest());

        assertEquals(BookingStatus.PENDING, response.status());
        assertEquals("12A", response.seatNumber());
        assertEquals(1, flight.getBookedSeats());
        verify(bookingRepository).saveAndFlush(any(Booking.class));
    }

    @Test
    void rejectsBookingWhenFlightIsFull() {
        flight.reserveSeat();
        stubUserAndFlight(flight);

        assertThrows(NotEnoughSeatsException.class, () -> service.create(createRequest()));

        assertEquals(1, flight.getBookedSeats());
        verify(bookingRepository, never()).saveAndFlush(any(Booking.class));
    }

    @Test
    void rejectsBookingInsideConfiguredCutoff() {
        Flight departingSoon = flightDepartingAt(Instant.now().plus(20, ChronoUnit.MINUTES));
        stubUserAndFlight(departingSoon);

        assertThrows(TooLateBookingException.class, () -> service.create(createRequest()));

        assertEquals(0, departingSoon.getBookedSeats());
        verify(bookingRepository, never()).saveAndFlush(any(Booking.class));
    }

    @Test
    void cancelsBookingAndReleasesSeatOnlyOnce() {
        flight.reserveSeat();
        Booking booking = new Booking(user, flight, "12A", ServiceClass.ECONOMY, PRICE);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        var cancel = new BookingUpdateRequest(null, null, null, BookingStatus.CANCELLED);

        assertEquals(BookingStatus.CANCELLED, service.update(BOOKING_ID, cancel).status());
        assertEquals(0, flight.getBookedSeats());

        assertEquals(BookingStatus.CANCELLED, service.update(BOOKING_ID, cancel).status());
        assertEquals(0, flight.getBookedSeats());
    }

    private void stubUserAndFlight(Flight availableFlight) {
        when(flightRepository.findByIdForUpdate(FLIGHT_ID))
                .thenReturn(Optional.of(availableFlight));

        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
    }

    private BookingCreateRequest createRequest() {
        return new BookingCreateRequest(USER_ID, FLIGHT_ID, "12A", ServiceClass.ECONOMY, PRICE);
    }

    private Flight flightDepartingAt(Instant departure) {
        return new Flight(
                "SU12", "UUEE", "ULLI", departure, departure.plus(2, ChronoUnit.HOURS), 1);
    }
}
