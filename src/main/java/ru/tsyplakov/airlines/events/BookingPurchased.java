package ru.tsyplakov.airlines.events;

import java.time.Instant;
import java.util.UUID;

public record BookingPurchased(
        UUID eventId, Long bookingId, Long flightId, String buyerEmail, Instant occurredAt) {
    public static final String TOPIC = "booking-events";
    public static final String DLT = TOPIC + ".DLT";
}
