package ru.tsyplakov.airlines.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@Entity
@Table(name = "bookings")
public class Booking extends BaseEntity {

    @Setter(AccessLevel.NONE)
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Setter(AccessLevel.NONE)
    @Column(name = "flight_id", nullable = false, updatable = false)
    private Long flightId;

    @Column(name = "seat_number", nullable = false, length = 5)
    private String seatNumber;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "service_class", nullable = false, columnDefinition = "service_class")
    private ServiceClass serviceClass;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "status", nullable = false, columnDefinition = "booking_status")
    private BookingStatus bookingStatus;

    @Column(name = "booked_at", nullable = false)
    private Instant bookedAt;

    protected Booking() {}

    public Booking(
            Long userId,
            Long flightId,
            String seatNumber,
            ServiceClass serviceClass,
            BigDecimal price) {
        this.userId = userId;
        this.flightId = flightId;
        this.seatNumber = seatNumber;
        this.serviceClass = serviceClass;
        this.price = price;
        this.bookingStatus = BookingStatus.PENDING;
        this.bookedAt = Instant.now();
    }
}