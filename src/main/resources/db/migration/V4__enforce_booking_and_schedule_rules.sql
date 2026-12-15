CREATE UNIQUE INDEX bookings_active_seat_unique
    ON bookings (flight_id, seat_number)
    WHERE status <> 'CANCELLED';

UPDATE flights AS flight
SET booked_seats = (
    SELECT COUNT(*)::INTEGER
    FROM bookings AS booking
    WHERE booking.flight_id = flight.id AND booking.status <> 'CANCELLED'
);

ALTER TABLE bookings
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE flights
    ADD CONSTRAINT flights_arrival_after_departure CHECK (arrival_time > departure_time);
