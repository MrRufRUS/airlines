package ru.tsyplakov.airlines.config;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import ru.tsyplakov.airlines.domain.BookingStrategy;

@Validated
@ConfigurationProperties(prefix = "app.booking")
public record BookingProperties(
        @PositiveOrZero int minLeadMinutes, @NotNull BookingStrategy strategy) {}
