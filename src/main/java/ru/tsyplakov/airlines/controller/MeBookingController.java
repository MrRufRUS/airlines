package ru.tsyplakov.airlines.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ru.tsyplakov.airlines.dto.PageResponse;
import ru.tsyplakov.airlines.dto.booking.*;
import ru.tsyplakov.airlines.service.BookingService;
import ru.tsyplakov.airlines.service.IdempotencyService;

@RestController
@RequestMapping("/api/v1/me/bookings")
public class MeBookingController {

    private final BookingService service;
    private final IdempotencyService idempotencyService;

    public MeBookingController(BookingService service, IdempotencyService idempotencyService) {

        this.service = service;
        this.idempotencyService = idempotencyService;
    }

    @GetMapping
    public PageResponse<BookingResponse> getAll(
            @AuthenticationPrincipal Jwt jwt,
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return PageResponse.from(service.getOwnBookings(userId(jwt), pageable));
    }

    @PostMapping
    public ResponseEntity<BookingResponse> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") UUID key,
            @Valid @RequestBody MyBookingCreateRequest request) {

        var result = idempotencyService.createBooking(userId(jwt), key, request);

        URI location =
                ServletUriComponentsBuilder.fromCurrentRequestUri()
                        .path("/{id}")
                        .buildAndExpand(result.body().id())
                        .toUri();

        return ResponseEntity.status(result.status()).location(location).body(result.body());
    }

    @GetMapping("/{id}")
    public BookingResponse getById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.getOwnById(id, userId(jwt));
    }

    @PatchMapping("/{id}")
    public BookingResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody BookingUpdateRequest request) {
        return service.updateOwn(id, userId(jwt), request);
    }

    private Long userId(Jwt jwt) {
        String id = jwt.getClaimAsString("userId");

        if (id == null) {
            throw new AccessDeniedException("Please sign in again");
        }

        return Long.valueOf(id);
    }
}
