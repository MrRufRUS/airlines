package ru.tsyplakov.airlines.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@Entity
@Table(name = "flights")
public class Flight extends BaseEntity {

    @Column(name = "flight_number", nullable = false, length = 10)
    private String flightNumber;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "departure_icao", nullable = false, length = 4)
    private String departureICAO;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "arrival_icao", nullable = false, length = 4)
    private String arrivalICAO;

    @Column(name = "departure_time", nullable = false)
    private Instant departureTime;

    @Column(name = "arrival_time", nullable = false)
    private Instant arrivalTime;

    @Column(nullable = false)
    private int capacity;

    @Setter(AccessLevel.NONE)
    @Column(name = "booked_seats", nullable = false)
    private int bookedSeats;

    @Setter(AccessLevel.NONE)
    @Version
    @Column(nullable = false)
    private long version;

    protected Flight() {}

    public Flight(
            String flightNumber,
            String departureICAO,
            String arrivalICAO,
            Instant departureTime,
            Instant arrivalTime,
            int capacity) {
        this.flightNumber = flightNumber;
        this.departureICAO = departureICAO;
        this.arrivalICAO = arrivalICAO;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.capacity = capacity;
    }

    public void reserveSeat() {
        bookedSeats++;
    }

    public void releaseSeat() {
        bookedSeats--;
    }
}
