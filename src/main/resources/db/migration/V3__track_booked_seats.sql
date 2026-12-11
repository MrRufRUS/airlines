ALTER TABLE flights
    ADD COLUMN booked_seats INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE flights AS flight
SET booked_seats = totals.booked_seats
FROM (
    SELECT flight_id, COUNT(*)::INTEGER AS booked_seats
    FROM bookings
    GROUP BY flight_id
) AS totals
WHERE totals.flight_id = flight.id;

ALTER TABLE flights
    ADD CONSTRAINT flights_booked_seats_in_capacity
        CHECK (booked_seats BETWEEN 0 AND capacity);
