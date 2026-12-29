package ru.tsyplakov.airlines.service;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tsyplakov.airlines.config.BookingProperties;
import ru.tsyplakov.airlines.domain.Booking;
import ru.tsyplakov.airlines.domain.BookingStatus;
import ru.tsyplakov.airlines.domain.Flight;
import ru.tsyplakov.airlines.domain.User;
import ru.tsyplakov.airlines.dto.booking.BookingCreateRequest;
import ru.tsyplakov.airlines.dto.booking.BookingResponse;
import ru.tsyplakov.airlines.dto.booking.BookingUpdateRequest;
import ru.tsyplakov.airlines.dto.booking.MyBookingCreateRequest;
import ru.tsyplakov.airlines.events.BookingPurchased;
import ru.tsyplakov.airlines.exception.NotEnoughSeatsException;
import ru.tsyplakov.airlines.exception.NotFoundException;
import ru.tsyplakov.airlines.exception.TooLateBookingException;
import ru.tsyplakov.airlines.mapper.BookingMapper;
import ru.tsyplakov.airlines.repository.BookingRepository;
import ru.tsyplakov.airlines.repository.FlightRepository;
import ru.tsyplakov.airlines.repository.OutboxRepository;
import ru.tsyplakov.airlines.repository.UserRepository;

@Service
public class BookingService extends BaseService<Booking, BookingResponse, BookingMapper> {
    private final FlightRepository flightRepository;
    private final UserRepository userRepository;
    private final BookingProperties bookingProperties;
    private final BookingRepository bookingRepository;
    private final EntityManager entityManager;
    private final OutboxRepository outbox;

    public BookingService(
            BookingRepository bookingRepository,
            BookingMapper bookingMapper,
            FlightRepository flightRepository,
            UserRepository userRepository,
            BookingProperties bookingProperties,
            EntityManager entityManager,
            OutboxRepository outbox) {
        super(bookingRepository, bookingMapper);
        this.flightRepository = flightRepository;
        this.userRepository = userRepository;
        this.bookingProperties = bookingProperties;
        this.bookingRepository = bookingRepository;
        this.entityManager = entityManager;
        this.outbox = outbox;
    }

    @Transactional
    public BookingResponse create(BookingCreateRequest request) {

        User user =
                userRepository
                        .findById(request.userId())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "User with id: "
                                                        + request.userId()
                                                        + " not found"));

        Flight flight = reserveSeat(request.flightId());

        Booking booking = mapper.toEntity(request, user, flight);

        Booking saved = repository.saveAndFlush(booking);
        outbox.enqueue(
                new BookingPurchased(
                        UUID.randomUUID(),
                        saved.getId(),
                        flight.getId(),
                        user.getEmail(),
                        saved.getBookedAt()));
        return mapper.toResponse(saved);
    }

    @Transactional
    public BookingResponse update(Long id, BookingUpdateRequest request) {

        Booking booking = findEntityById(id);

        boolean wasCancelled = booking.getBookingStatus() == BookingStatus.CANCELLED;

        if (request.status() == BookingStatus.CANCELLED && !wasCancelled) {

            booking.getFlight().releaseSeat();

        } else if (request.status() != null
                && request.status() != BookingStatus.CANCELLED
                && wasCancelled) {

            reserveSeat(booking.getFlight().getId());
        }

        return mapper.toResponse(mapper.updateEntity(booking, request));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Booking booking = findEntityById(id);
        if (booking.getBookingStatus() != BookingStatus.CANCELLED) {
            booking.getFlight().releaseSeat();
        }
        repository.delete(booking);
    }

    private Flight reserveSeatPessimistically(Long flightId) {

        Flight flight =
                flightRepository
                        .findByIdForUpdate(flightId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "Flight with id: " + flightId + " not found"));

        entityManager.refresh(flight);

        validateBookingTime(flight);

        if (flight.getBookedSeats() >= flight.getCapacity()) {
            throw new NotEnoughSeatsException(
                    "Not enough seats available for flight with id: " + flightId);
        }

        flight.reserveSeat();

        return flight;
    }

    private Flight reserveSeatAtomically(Long flightId) {

        int updatedRows =
                flightRepository.reserveSeatAtomically(
                        flightId, bookingProperties.minLeadMinutes());

        Flight flight =
                flightRepository
                        .findById(flightId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "Flight with id: " + flightId + " not found"));

        entityManager.refresh(flight);

        if (updatedRows == 0) {
            validateBookingTime(flight);

            throw new NotEnoughSeatsException(
                    "Unable to reserve a seat for flight with id: " + flightId);
        }

        return flight;
    }

    private void validateBookingTime(Flight flight) {

        Instant bookingClosesAt =
                flight.getDepartureTime()
                        .minus(bookingProperties.minLeadMinutes(), ChronoUnit.MINUTES);

        if (!Instant.now().isBefore(bookingClosesAt)) {
            throw new TooLateBookingException("Booking for this flight is closed");
        }
    }

    private Flight reserveSeat(Long flightId) {

        return switch (bookingProperties.strategy()) {
            case PESSIMISTIC -> reserveSeatPessimistically(flightId);
            case ATOMIC -> reserveSeatAtomically(flightId);
        };
    }

    @Transactional
    public BookingResponse createOwn(Long userId, MyBookingCreateRequest request) {
        return create(
                new BookingCreateRequest(
                        userId,
                        request.flightId(),
                        request.seatNumber(),
                        request.serviceClass(),
                        request.price()));
    }

    @Transactional(readOnly = true)
    public BookingResponse getOwnById(Long id, Long userId) {
        Booking booking = findEntityById(id);
        checkOwner(booking, userId);
        return mapper.toResponse(booking);
    }

    @Transactional
    public BookingResponse updateOwn(Long id, Long userId, BookingUpdateRequest request) {
        Booking booking = findEntityById(id);
        checkOwner(booking, userId);
        return update(id, request);
    }

    private void checkOwner(Booking booking, Long userId) {
        if (!booking.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("This booking belongs to another user");
        }
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> getOwnBookings(Long userId, Pageable pageable) {
        return getPage(pageable, page -> bookingRepository.findAllByUser_Id(userId, page));
    }
}
