#!/usr/bin/env bash

set -euo pipefail

cd "$(dirname "$0")/.."

STRATEGY="${1:-}"

case "$STRATEGY" in
    PESSIMISTIC|ATOMIC)
        ;;
    *)
        echo "Usage: bash load/run.sh PESSIMISTIC|ATOMIC"
        exit 1
        ;;
esac

export APP_BOOKING_STRATEGY="$STRATEGY"
export K6_UID="$(id -u)"
export K6_GID="$(id -g)"

PROJECT="airlines-k6-${STRATEGY,,}-$(date +%s)-$$"

COMPOSE=(
    docker compose
    -p "$PROJECT"
    -f compose.yaml
    -f load/compose.k6.yaml
)

mkdir -p load/results

cleanup() {
    "${COMPOSE[@]}" down -v
}

trap cleanup EXIT

"${COMPOSE[@]}" up --build -d app1

RESULT=0

"${COMPOSE[@]}" run --rm k6 || RESULT=$?

"${COMPOSE[@]}" exec -T postgres psql -U app -d app -c "
    SELECT
        f.id,
        f.capacity,
        f.booked_seats,
        f.capacity - f.booked_seats AS remaining_seats,
        COUNT(b.id) AS bookings,
        COUNT(DISTINCT b.seat_number) AS unique_seats,
        COUNT(DISTINCT b.user_id) AS unique_buyers
    FROM flights f
    LEFT JOIN bookings b ON b.flight_id = f.id
    WHERE f.flight_number = 'K6LOAD100'
    GROUP BY f.id, f.capacity, f.booked_seats;
" | tee "load/results/${STRATEGY}-db.txt"

exit "$RESULT"
