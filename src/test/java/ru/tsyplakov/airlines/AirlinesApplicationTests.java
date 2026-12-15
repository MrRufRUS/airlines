package ru.tsyplakov.airlines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.tsyplakov.airlines.domain.BookingStatus;
import ru.tsyplakov.airlines.domain.ServiceClass;
import ru.tsyplakov.airlines.dto.booking.BookingCreateRequest;
import ru.tsyplakov.airlines.dto.booking.BookingUpdateRequest;
import ru.tsyplakov.airlines.dto.flight.FlightCreateRequest;
import ru.tsyplakov.airlines.dto.user.UserCreateRequest;
import ru.tsyplakov.airlines.repository.FlightRepository;
import ru.tsyplakov.airlines.service.BookingService;
import ru.tsyplakov.airlines.service.FlightService;
import ru.tsyplakov.airlines.service.UserService;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class AirlinesApplicationTests {

    @Container @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired private BookingService bookingService;
    @Autowired private FlightService flightService;
    @Autowired private UserService userService;
    @Autowired private FlightRepository flightRepository;

    @Test
    void rollsBackDuplicateBookingAndAllowsRebookingAfterCancellation() {
        var user =
                userService.create(
                        new UserCreateRequest(
                                "TEST PASSENGER",
                                UUID.randomUUID() + "@example.com",
                                "TestPassword123!"));

        Instant departure = Instant.now().plus(7, ChronoUnit.DAYS);
        var flight =
                flightService.create(
                        new FlightCreateRequest(
                                "LAB4",
                                "UUEE",
                                "ULLI",
                                departure,
                                departure.plus(2, ChronoUnit.HOURS),
                                2));

        var request =
                new BookingCreateRequest(
                        user.id(),
                        flight.id(),
                        "12A",
                        ServiceClass.ECONOMY,
                        new BigDecimal("1500.00"));

        var firstBooking = bookingService.create(request);
        assertEquals(1, bookedSeats(flight.id()));

        assertThrows(DataIntegrityViolationException.class, () -> bookingService.create(request));
        assertEquals(1, bookedSeats(flight.id()));

        var cancel = new BookingUpdateRequest(null, null, null, BookingStatus.CANCELLED);
        assertEquals(
                BookingStatus.CANCELLED, bookingService.update(firstBooking.id(), cancel).status());
        assertEquals(0, bookedSeats(flight.id()));

        var secondBooking = bookingService.create(request);
        assertNotEquals(firstBooking.id(), secondBooking.id());
        assertEquals(BookingStatus.PENDING, secondBooking.status());
        assertEquals("12A", secondBooking.seatNumber());
        assertEquals(1, bookedSeats(flight.id()));
    }

    private int bookedSeats(Long flightId) {
        return flightRepository.findById(flightId).orElseThrow().getBookedSeats();
    }
}
