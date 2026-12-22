package ru.tsyplakov.airlines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import ru.tsyplakov.airlines.config.AccountPrincipal;
import ru.tsyplakov.airlines.config.BookingProperties;
import ru.tsyplakov.airlines.domain.ServiceClass;
import ru.tsyplakov.airlines.dto.booking.MyBookingCreateRequest;
import ru.tsyplakov.airlines.dto.flight.FlightCreateRequest;
import ru.tsyplakov.airlines.repository.FlightRepository;
import ru.tsyplakov.airlines.repository.UserRepository;
import ru.tsyplakov.airlines.service.FlightService;
import ru.tsyplakov.airlines.service.TokenService;
import tools.jackson.databind.ObjectMapper;

abstract class BookingConcurrencyTest {

    private static final int BUYERS = 200;
    private static final int CAPACITY = 20;

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private FlightService flightService;
    @Autowired private FlightRepository flightRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenService tokenService;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private BookingProperties bookingProperties;

    private record Purchase(String token, UUID idempotencyKey, String body) {}

    @RepeatedTest(10)
    void concurrentBookingsDoNotOversell() throws Exception {

        long flightId = createFlight(CAPACITY);

        List<Purchase> purchases = createPurchases(flightId, BUYERS);

        List<MockHttpServletResponse> responses = runConcurrently(purchases);

        Map<Integer, Long> statuses =
                responses.stream()
                        .collect(
                                Collectors.groupingBy(
                                        MockHttpServletResponse::getStatus, Collectors.counting()));

        assertEquals(
                Map.of(
                        201, 20L,
                        409, 180L),
                statuses);

        for (var response : responses) {
            if (response.getStatus() == 409) {
                String title = JsonPath.read(response.getContentAsString(), "$.title");

                assertEquals("Not Enough Seats", title);
            }
        }

        assertBookingState(flightId, CAPACITY);

        var flight = flightRepository.findById(flightId).orElseThrow();

        assertEquals(0, flight.getCapacity() - flight.getBookedSeats());

        System.out.printf(
                "Strategy: %s, successful: %d, rejected: %d, remaining: %d%n",
                bookingProperties.strategy(),
                statuses.get(201),
                statuses.get(409),
                flight.getCapacity() - flight.getBookedSeats());
    }

    @Test
    void concurrentRetriesCreateOnlyOneBooking() throws Exception {

        long flightId = createFlight(CAPACITY);

        Purchase purchase = createPurchases(flightId, 1).getFirst();

        var responses = runConcurrently(List.of(purchase, purchase));

        assertEquals(201, responses.get(0).getStatus());
        assertEquals(201, responses.get(1).getStatus());

        Number firstId = JsonPath.read(responses.get(0).getContentAsString(), "$.id");

        Number secondId = JsonPath.read(responses.get(1).getContentAsString(), "$.id");

        assertEquals(firstId.longValue(), secondId.longValue());

        assertBookingState(flightId, 1);
    }

    private long createFlight(int capacity) {

        Instant departure = Instant.now().plus(7, ChronoUnit.DAYS);

        return flightService
                .create(
                        new FlightCreateRequest(
                                "TEST200",
                                "UUEE",
                                "ULLI",
                                departure,
                                departure.plus(2, ChronoUnit.HOURS),
                                capacity))
                .id();
    }

    private List<Purchase> createPurchases(long flightId, int count) {

        String prefix = UUID.randomUUID().toString();
        String passwordHash = passwordEncoder.encode("TestPassword123!");

        List<Long> userIds =
                jdbcTemplate.queryForList(
                        """
                INSERT INTO users (
                    full_name,
                    email,
                    password_hash,
                    role
                )
                SELECT
                    'TEST PASSENGER',
                    ? || '-' || number || '@example.com',
                    ?,
                    'PASSENGER'
                FROM generate_series(1, ?) AS series(number)
                RETURNING id
                """,
                        Long.class,
                        prefix,
                        passwordHash,
                        count);

        var users = userRepository.findAllById(userIds);

        List<Purchase> purchases = new ArrayList<>();

        for (int i = 0; i < users.size(); i++) {

            var principal = new AccountPrincipal(users.get(i));

            var authentication =
                    UsernamePasswordAuthenticationToken.authenticated(
                            principal, null, principal.getAuthorities());

            String token = tokenService.issue(authentication);

            var request =
                    new MyBookingCreateRequest(
                            flightId,
                            (i + 1) + "A",
                            ServiceClass.ECONOMY,
                            new BigDecimal("1500.00"));

            purchases.add(
                    new Purchase(
                            token, UUID.randomUUID(), objectMapper.writeValueAsString(request)));
        }

        assertEquals(count, purchases.size());

        return purchases;
    }

    private List<MockHttpServletResponse> runConcurrently(List<Purchase> purchases)
            throws Exception {

        ExecutorService executor = Executors.newFixedThreadPool(purchases.size());

        CountDownLatch ready = new CountDownLatch(purchases.size());
        CountDownLatch start = new CountDownLatch(1);

        List<Future<MockHttpServletResponse>> futures = new ArrayList<>();

        try {
            for (Purchase purchase : purchases) {

                futures.add(
                        executor.submit(
                                () -> {
                                    ready.countDown();

                                    if (!start.await(30, TimeUnit.SECONDS)) {
                                        throw new IllegalStateException("Start signal timeout");
                                    }

                                    return mockMvc.perform(
                                                    post("/api/v1/me/bookings")
                                                            .header(
                                                                    HttpHeaders.AUTHORIZATION,
                                                                    "Bearer " + purchase.token())
                                                            .header(
                                                                    "Idempotency-Key",
                                                                    purchase.idempotencyKey())
                                                            .contentType(MediaType.APPLICATION_JSON)
                                                            .content(purchase.body()))
                                            .andReturn()
                                            .getResponse();
                                }));
            }

            assertTrue(ready.await(30, TimeUnit.SECONDS), "Not all buyers are ready");

            start.countDown();

            List<MockHttpServletResponse> responses = new ArrayList<>();

            for (var future : futures) {
                responses.add(future.get(120, TimeUnit.SECONDS));
            }

            return responses;

        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(30, TimeUnit.SECONDS);
        }
    }

    private void assertBookingState(long flightId, int expected) {

        var flight = flightRepository.findById(flightId).orElseThrow();

        Long bookingCount =
                jdbcTemplate.queryForObject(
                        """
                SELECT COUNT(*)
                FROM bookings
                WHERE flight_id = ?
                """,
                        Long.class,
                        flightId);

        Long uniqueSeats =
                jdbcTemplate.queryForObject(
                        """
                SELECT COUNT(DISTINCT seat_number)
                FROM bookings
                WHERE flight_id = ?
                """,
                        Long.class,
                        flightId);

        Long uniqueUsers =
                jdbcTemplate.queryForObject(
                        """
                SELECT COUNT(DISTINCT user_id)
                FROM bookings
                WHERE flight_id = ?
                """,
                        Long.class,
                        flightId);

        assertEquals(expected, flight.getBookedSeats());
        assertEquals(Long.valueOf(expected), bookingCount);
        assertEquals(Long.valueOf(expected), uniqueSeats);
        assertEquals(Long.valueOf(expected), uniqueUsers);

        assertTrue(flight.getBookedSeats() <= flight.getCapacity());
        assertTrue(flight.getBookedSeats() >= 0);
    }
}
