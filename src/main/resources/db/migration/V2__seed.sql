-- Demo passengers. Password for each account: AirlinesDemo2026!
-- Flight numbers and routes are real; dates, capacities and bookings are sample data.
WITH seed_users AS (
    INSERT INTO users (full_name, email, password_hash)
    VALUES
        ('ANNA MOROZOVA', 'anna.morozova@example.com', '$2a$10$pFmNF/xtJjvFEt5MGFR3lea.TGApvgFenk2DLIOyC97d3NRcBI0KS'),
        ('ILIA SOKOLOV', 'ilya.sokolov@example.com', '$2a$10$g2JBbw29g4MY9ZWacjHxSOkGTe3.NYfeUlrPNtrZ6B3gEp4wRXo2m'),
        ('MARIIA VOLKOVA', 'maria.volkova@example.com', '$2a$10$fCFz2kjQkaAJR9wB7opOQO9kSI2gnquDh6roq0zj097p2BPbHIWn6'),
        ('DENIS KRYLOV', 'denis.krylov@example.com', '$2a$10$.O4Ks24xx0qJTQ6/1DABGeHgtPZLQGrJd6W/IM0hfM1ZuB261kxzu'),
        ('ELENA BELOVA', 'elena.belova@example.com', '$2a$10$aKP9VWRrphCxLBTNzfyGbOpzEP6F352R5RTpv8kYzjsgrHUFikA8a')
    RETURNING id, email
),
seed_flights AS (
    INSERT INTO flights (
        flight_number, departure_icao, arrival_icao, departure_time, arrival_time, capacity
    )
    VALUES
        -- Sheremetyevo to Pulkovo, Khrabrovo, Sochi, Kazan and Vladivostok.
        ('SU12',   'UUEE', 'ULLI', CURRENT_TIMESTAMP + INTERVAL '48 hours',
                                  CURRENT_TIMESTAMP + INTERVAL '49 hours 35 minutes', 158),
        ('SU1000', 'UUEE', 'UMKK', CURRENT_TIMESTAMP + INTERVAL '72 hours',
                                  CURRENT_TIMESTAMP + INTERVAL '74 hours 55 minutes', 183),
        ('SU1122', 'UUEE', 'URSS', CURRENT_TIMESTAMP + INTERVAL '96 hours',
                                  CURRENT_TIMESTAMP + INTERVAL '99 hours 45 minutes', 183),
        ('SU1190', 'UUEE', 'UWKD', CURRENT_TIMESTAMP + INTERVAL '120 hours',
                                  CURRENT_TIMESTAMP + INTERVAL '121 hours 35 minutes', 158),
        ('SU1700', 'UUEE', 'UHWW', CURRENT_TIMESTAMP + INTERVAL '144 hours',
                                  CURRENT_TIMESTAMP + INTERVAL '152 hours 40 minutes', 296),
        -- Domodedovo to Tolmachevo.
        ('S72501', 'UUDD', 'UNNT', CURRENT_TIMESTAMP + INTERVAL '168 hours',
                                  CURRENT_TIMESTAMP + INTERVAL '172 hours 10 minutes', 174)
    RETURNING id, flight_number
)
INSERT INTO bookings (user_id, flight_id, seat_number, service_class, price, status)
SELECT u.id, f.id, b.seat_number, b.service_class::service_class, b.price, b.status::booking_status
FROM (
    VALUES
        ('anna.morozova@example.com', 'SU12', '12A', 'ECONOMY', 6200.00, 'CONFIRMED'),
        ('ilya.sokolov@example.com', 'SU12', '3C', 'BUSINESS', 19800.00, 'PENDING'),
        ('maria.volkova@example.com', 'SU1000', '16F', 'ECONOMY', 7800.00, 'CONFIRMED'),
        ('denis.krylov@example.com', 'SU1122', '20D', 'ECONOMY', 11400.00, 'CANCELLED'),
        ('elena.belova@example.com', 'SU1122', '2A', 'BUSINESS', 31800.00, 'CONFIRMED'),
        ('anna.morozova@example.com', 'SU1190', '14B', 'ECONOMY', 6900.00, 'PENDING'),
        ('ilya.sokolov@example.com', 'SU1700', '1A', 'FIRST', 108000.00, 'CONFIRMED'),
        ('maria.volkova@example.com', 'SU1700', '25C', 'ECONOMY', 24000.00, 'CONFIRMED'),
        ('denis.krylov@example.com', 'S72501', '19F', 'ECONOMY', 13900.00, 'PENDING'),
        ('elena.belova@example.com', 'S72501', '2D', 'BUSINESS', 38600.00, 'CANCELLED')
) AS b(email, flight_number, seat_number, service_class, price, status)
JOIN seed_users u ON u.email = b.email
JOIN seed_flights f ON f.flight_number = b.flight_number;
