package ru.tsyplakov.airlines.config;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.booking.rate-limit")
public record BookingRateLimitProperties(@Positive int requests, Duration window) {

    public BookingRateLimitProperties {
        if (window == null || window.compareTo(Duration.ofSeconds(1)) < 0) {
            throw new IllegalArgumentException("Rate limit window must be at least one second");
        }
    }
}
