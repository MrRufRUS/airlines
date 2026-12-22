package ru.tsyplakov.airlines.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tsyplakov.airlines.dto.booking.BookingResponse;
import ru.tsyplakov.airlines.dto.booking.MyBookingCreateRequest;
import ru.tsyplakov.airlines.exception.IdempotencyConflictException;
import ru.tsyplakov.airlines.repository.IdempotencyRepository;
import tools.jackson.databind.ObjectMapper;

@Service
public class IdempotencyService {

    private final IdempotencyRepository repository;
    private final BookingService bookingService;
    private final ObjectMapper objectMapper;

    public IdempotencyService(
            IdempotencyRepository repository,
            BookingService bookingService,
            ObjectMapper objectMapper) {

        this.repository = repository;
        this.bookingService = bookingService;
        this.objectMapper = objectMapper;
    }

    public record BookingResult(int status, BookingResponse body) {}

    @Transactional
    public BookingResult createBooking(Long userId, UUID key, MyBookingCreateRequest request) {

        String hash = calculateHash(request);

        var record = repository.claim(userId, key, hash);

        if (!record.requestHash().equals(hash)) {
            throw new IdempotencyConflictException(
                    "Idempotency-Key was already used with a different request");
        }

        if (record.responseStatus() != null) {
            BookingResponse response =
                    objectMapper.readValue(record.responseBody(), BookingResponse.class);

            return new BookingResult(record.responseStatus(), response);
        }

        BookingResponse response = bookingService.createOwn(userId, request);

        int status = HttpStatus.CREATED.value();

        repository.complete(userId, key, status, objectMapper.writeValueAsString(response));

        return new BookingResult(status, response);
    }

    private String calculateHash(MyBookingCreateRequest request) {
        try {
            byte[] body =
                    objectMapper.writeValueAsBytes(
                            List.of(
                                    request.flightId(),
                                    request.seatNumber(),
                                    request.serviceClass().name(),
                                    request.price().stripTrailingZeros().toPlainString()));

            byte[] hash = MessageDigest.getInstance("SHA-256").digest(body);

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    @Scheduled(fixedDelay = 60_000)
    public void deleteExpiredKeys() {
        repository.deleteExpired();
    }
}
