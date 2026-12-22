package ru.tsyplakov.airlines.service;

import java.util.List;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ru.tsyplakov.airlines.config.BookingRateLimitProperties;
import ru.tsyplakov.airlines.exception.RateLimitExceededException;

@Service
public class BookingRateLimiter {

    private static final String KEY_PREFIX = "rate-limit:booking:";

    private static final RedisScript<Long> SCRIPT =
            RedisScript.of(new ClassPathResource("redis/booking-rate-limit.lua"), Long.class);

    private final StringRedisTemplate redisTemplate;
    private final BookingRateLimitProperties properties;

    public BookingRateLimiter(
            StringRedisTemplate redisTemplate, BookingRateLimitProperties properties) {

        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    public void check(Long userId) {

        String key = KEY_PREFIX + userId;

        Long retryAfter;

        try {
            retryAfter =
                    redisTemplate.execute(
                            SCRIPT,
                            List.of(key),
                            String.valueOf(properties.requests()),
                            String.valueOf(properties.window().toMillis()),
                            UUID.randomUUID().toString());

        } catch (DataAccessException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Booking rate limiter is unavailable", ex);
        }

        if (retryAfter == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Booking rate limiter is unavailable");
        }

        if (retryAfter > 0) {
            throw new RateLimitExceededException(retryAfter);
        }
    }
}
