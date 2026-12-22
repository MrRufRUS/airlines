package ru.tsyplakov.airlines;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import ru.tsyplakov.airlines.domain.BookingStatus;
import ru.tsyplakov.airlines.domain.ServiceClass;
import ru.tsyplakov.airlines.domain.UserRole;
import ru.tsyplakov.airlines.dto.auth.LoginRequest;
import ru.tsyplakov.airlines.dto.booking.BookingCreateRequest;
import ru.tsyplakov.airlines.dto.booking.BookingUpdateRequest;
import ru.tsyplakov.airlines.dto.booking.MyBookingCreateRequest;
import ru.tsyplakov.airlines.dto.flight.FlightCreateRequest;
import ru.tsyplakov.airlines.dto.user.UserCreateRequest;
import ru.tsyplakov.airlines.repository.FlightRepository;
import ru.tsyplakov.airlines.repository.UserRepository;
import ru.tsyplakov.airlines.service.BookingService;
import ru.tsyplakov.airlines.service.FlightService;
import ru.tsyplakov.airlines.service.UserService;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "spring.cache.type=redis")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class AirlinesApplicationTests {

    private static final String TEST_PASSWORD = "TestPassword123!";

    @Container @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> redis =
            new GenericContainer<>(DockerImageName.parse("redis:7")).withExposedPorts(6379);

    @Autowired private BookingService bookingService;
    @Autowired private FlightService flightService;
    @Autowired private UserService userService;
    @Autowired private FlightRepository flightRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private StringRedisTemplate redisTemplate;
    @Autowired private CacheManager cacheManager;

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

    @Test
    void jwtRestrictsBookingAccessToItsOwner() throws Exception {
        String ownerEmail = UUID.randomUUID() + "@example.com";
        long ownerId = registerPassenger(ownerEmail);
        String otherEmail = UUID.randomUUID() + "@example.com";
        registerPassenger(otherEmail);

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(new LoginRequest(ownerEmail, "WrongPassword"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        String ownerToken = login(ownerEmail);
        String otherToken = login(otherEmail);
        long flightId = createFlight("JWT5");

        mockMvc.perform(get("/api/v1/me/bookings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/bookings").header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isForbidden());

        var booking =
                new MyBookingCreateRequest(
                        flightId, "12A", ServiceClass.ECONOMY, new BigDecimal("1500.00"));
        String created =
                mockMvc.perform(
                                post("/api/v1/me/bookings")
                                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(json(booking)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        Number responseUserId = JsonPath.read(created, "$.userId");
        long bookingId = ((Number) JsonPath.read(created, "$.id")).longValue();
        assertEquals(ownerId, responseUserId.longValue());

        mockMvc.perform(get("/api/v1/me/bookings").header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/v1/me/bookings").header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(
                        get("/api/v1/me/bookings/{id}", bookingId)
                                .header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isForbidden());

        var cancel = new BookingUpdateRequest(null, null, null, BookingStatus.CANCELLED);
        mockMvc.perform(
                        patch("/api/v1/me/bookings/{id}", bookingId)
                                .header(HttpHeaders.AUTHORIZATION, otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(cancel)))
                .andExpect(status().isForbidden());
        assertEquals(1, bookedSeats(flightId));

        mockMvc.perform(
                        patch("/api/v1/me/bookings/{id}", bookingId)
                                .header(HttpHeaders.AUTHORIZATION, ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(cancel)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals(0, bookedSeats(flightId));
        mockMvc.perform(
                        delete("/api/v1/bookings/{id}", bookingId)
                                .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void cachesFlightAsJsonAndEvictsAfterUpdateAndDeletion() throws Exception {
        String adminEmail = UUID.randomUUID() + "@example.com";
        registerPassenger(adminEmail);
        var admin = userRepository.findByEmail(adminEmail).orElseThrow();
        admin.setRole(UserRole.ADMIN);
        userRepository.saveAndFlush(admin);
        String token = login(adminEmail);
        long flightId = createFlight("CACHE5");
        String key = "flights::" + flightId;
        assertInstanceOf(RedisCacheManager.class, cacheManager);

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/flights'].get.security").isEmpty());

        assertNull(redisTemplate.opsForValue().get(key));
        mockMvc.perform(get("/api/v1/flights/{id}", flightId)).andExpect(status().isOk());
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> assertNotNull(redisTemplate.opsForValue().get(key)));
        String cached = redisTemplate.opsForValue().get(key);
        assertEquals("CACHE5", JsonPath.read(cached, "$.flightNumber"));
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        assertNotNull(ttl);
        assertTrue(ttl > 0 && ttl <= 600);
        mockMvc.perform(get("/api/v1/flights/{id}", flightId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flightNumber").value("CACHE5"));

        mockMvc.perform(
                        patch("/api/v1/flights/{id}", flightId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"flightNumber\":\"CACHE6\"}"))
                .andExpect(status().isOk());
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> assertNull(redisTemplate.opsForValue().get(key)));

        mockMvc.perform(get("/api/v1/flights/{id}", flightId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flightNumber").value("CACHE6"));
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(
                        () -> {
                            String updated = redisTemplate.opsForValue().get(key);
                            assertNotNull(updated);
                            assertEquals("CACHE6", JsonPath.read(updated, "$.flightNumber"));
                        });

        mockMvc.perform(
                        delete("/api/v1/flights/{id}", flightId)
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> assertNull(redisTemplate.opsForValue().get(key)));
        mockMvc.perform(get("/api/v1/flights/{id}", flightId)).andExpect(status().isNotFound());
    }

    private long createFlight(String flightNumber) {
        Instant departure = Instant.now().plus(7, ChronoUnit.DAYS);
        return flightService
                .create(
                        new FlightCreateRequest(
                                flightNumber,
                                "UUEE",
                                "ULLI",
                                departure,
                                departure.plus(2, ChronoUnit.HOURS),
                                2))
                .id();
    }

    private long registerPassenger(String email) throws Exception {
        var request = new UserCreateRequest("TEST PASSENGER", email, TEST_PASSWORD);
        String response =
                mockMvc.perform(
                                post("/api/v1/auth/register")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(json(request)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.role").value("PASSENGER"))
                        .andExpect(jsonPath("$.passwordHash").doesNotExist())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        mockMvc.perform(
                        post("/api/v1/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(request)))
                .andExpect(status().isConflict());
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String login(String email) throws Exception {
        String response =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(json(new LoginRequest(email, TEST_PASSWORD))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.accessToken");
    }

    @Test
    void rejectsSixthBookingAttempt() throws Exception {

        String email = UUID.randomUUID() + "@example.com";

        long userId = registerPassenger(email);
        String token = login(email);
        long flightId = createFlight("RATE5");

        String key = UUID.randomUUID().toString();

        var request =
                new MyBookingCreateRequest(
                        flightId, "12A", ServiceClass.ECONOMY, new BigDecimal("1500.00"));

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(
                            post("/api/v1/me/bookings")
                                    .header(HttpHeaders.AUTHORIZATION, token)
                                    .header("Idempotency-Key", key)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(json(request)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(
                        post("/api/v1/me/bookings")
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(request)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        assertEquals(1, bookedSeats(flightId));

        assertEquals(
                Long.valueOf(5), redisTemplate.opsForZSet().zCard("rate-limit:booking:" + userId));
    }

    private String json(Object value) {
        return objectMapper.writeValueAsString(value);
    }
}
