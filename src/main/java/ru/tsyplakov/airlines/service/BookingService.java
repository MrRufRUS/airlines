package ru.tsyplakov.airlines.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import ru.tsyplakov.airlines.exception.NotEnoughSeatsException;
import ru.tsyplakov.airlines.exception.NotFoundException;
import ru.tsyplakov.airlines.exception.TooLateBookingException;
import ru.tsyplakov.airlines.mapper.BookingMapper;
import ru.tsyplakov.airlines.repository.BookingRepository;
import ru.tsyplakov.airlines.repository.FlightRepository;
import ru.tsyplakov.airlines.repository.UserRepository;

@Service
public class BookingService extends BaseService<Booking, BookingResponse, BookingMapper> {
    private final FlightRepository flightRepository;
    private final UserRepository userRepository;
    private final BookingProperties bookingProperties;
    private final BookingRepository bookingRepository;

    public BookingService(
            BookingRepository bookingRepository,
            BookingMapper bookingMapper,
            FlightRepository flightRepository,
            UserRepository userRepository,
            BookingProperties bookingProperties) {
        super(bookingRepository, bookingMapper);
        this.flightRepository = flightRepository;
        this.userRepository = userRepository;
        this.bookingProperties = bookingProperties;
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public BookingResponse create(BookingCreateRequest request) {
        Flight flight =
                flightRepository
                        .findById(request.flightId())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "Flight with id: "
                                                        + request.flightId()
                                                        + " not found"));
        User user =
                userRepository
                        .findById(request.userId())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "User with id: "
                                                        + request.userId()
                                                        + " not found"));
        reserveSeat(flight);
        return mapper.toResponse(repository.saveAndFlush(mapper.toEntity(request, user, flight)));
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
            reserveSeat(booking.getFlight());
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

    private void reserveSeat(Flight flight) {
        Instant bookingClosesAt =
                flight.getDepartureTime()
                        .minus(bookingProperties.minLeadMinutes(), ChronoUnit.MINUTES);
        if (!Instant.now().isBefore(bookingClosesAt)) {
            throw new TooLateBookingException("Booking for this flight is closed");
        }
        if (flight.getBookedSeats() >= flight.getCapacity()) {
            throw new NotEnoughSeatsException(
                    "Not enough seats available for flight with id: " + flight.getId());
        }
        flight.reserveSeat();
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
