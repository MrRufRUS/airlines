import http from 'k6/http';
import exec from 'k6/execution';
import { fail, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const STRATEGY = __ENV.STRATEGY || 'PESSIMISTIC';

const BUYERS = 1000;
const CAPACITY = 100;
const PASSWORD = 'LoadTestPassword123!';

const requests = new Counter('booking_requests');
const created = new Counter('booking_created');
const conflicts = new Counter('booking_conflicts');
const rateLimited = new Counter('booking_rate_limited');
const unexpected = new Counter('booking_unexpected');
const invalidConflicts = new Counter('booking_invalid_conflicts');

const duration = new Trend('booking_duration', true);
const startedAt = new Trend('booking_started_at');
const finishedAt = new Trend('booking_finished_at');

export const options = {
    scenarios: {
        flash_sale: {
            executor: 'per-vu-iterations',
            vus: BUYERS,
            iterations: 1,
            maxDuration: '5m',
        },
    },

    setupTimeout: '15m',

    batch: 20,
    batchPerHost: 20,

    summaryTrendStats: [
        'min',
        'avg',
        'med',
        'p(95)',
        'p(99)',
        'max',
    ],

    thresholds: {
        booking_requests: ['count==1000'],
        booking_created: ['count==100'],
        booking_conflicts: ['count==900'],
        booking_rate_limited: ['count==0'],
        booking_unexpected: ['count==0'],
        booking_invalid_conflicts: ['count==0'],
    },
};

function headers(token) {
    return {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
    };
}

function waitForApplication() {
    for (let i = 0; i < 60; i++) {
        const response = http.get(
            `${BASE_URL}/actuator/health`,
            { timeout: '3s' },
        );

        if (response.status === 200
            && response.json('status') === 'UP') {
            return;
        }

        sleep(1);
    }

    fail('Application is unavailable');
}

export function setup() {

    waitForApplication();

    const prefix = crypto.randomUUID();
    const tokens = [];

    for (let offset = 0; offset < BUYERS; offset += 20) {

        const users = Array.from(
            { length: Math.min(20, BUYERS - offset) },
            (_, index) => ({
                fullName: 'LOAD TEST PASSENGER',
                email: `${prefix}-${offset + index}@example.com`,
                password: PASSWORD,
            }),
        );

        const registrations = http.batch(users.map(user => ({
            method: 'POST',
            url: `${BASE_URL}/api/v1/auth/register`,
            body: JSON.stringify(user),
            params: { headers: headers() },
        })));

        for (const response of registrations) {
            if (response.status !== 201) {
                fail(`Registration failed: ${response.status}`);
            }
        }

        const logins = http.batch(users.map(user => ({
            method: 'POST',
            url: `${BASE_URL}/api/v1/auth/login`,
            body: JSON.stringify({
                email: user.email,
                password: user.password,
            }),
            params: { headers: headers() },
        })));

        for (const response of logins) {
            if (response.status !== 200) {
                fail(`Login failed: ${response.status}`);
            }

            tokens.push(response.json('accessToken'));
        }
    }

    const departureTime = new Date(
        Date.now() + 7 * 24 * 60 * 60 * 1000,
    );

    const arrivalTime = new Date(
        departureTime.getTime() + 2 * 60 * 60 * 1000,
    );

    const flight = http.post(
        `${BASE_URL}/api/v1/flights`,
        JSON.stringify({
            flightNumber: 'K6LOAD100',
            departureICAO: 'UUEE',
            arrivalICAO: 'ULLI',
            departureTime: departureTime.toISOString(),
            arrivalTime: arrivalTime.toISOString(),
            capacity: CAPACITY,
        }),
        {
            headers: headers(tokens[0]),
        },
    );

    if (flight.status !== 201) {
        fail(`Flight creation failed: ${flight.status}`);
    }

    console.log(`Strategy: ${STRATEGY}`);
    console.log(`Prepared buyers: ${tokens.length}`);
    console.log(`Flight ID: ${flight.json('id')}`);

    return {
        flightId: flight.json('id'),
        tokens: tokens,
    };
}

export default function (data) {

    const buyerIndex = exec.vu.idInTest - 1;
    const token = data.tokens[buyerIndex];

    const body = JSON.stringify({
        flightId: data.flightId,
        seatNumber: `${buyerIndex + 1}A`,
        serviceClass: 'ECONOMY',
        price: 15000,
    });

    startedAt.add(Date.now());

    const response = http.post(
        `${BASE_URL}/api/v1/me/bookings`,
        body,
        {
            headers: {
                ...headers(token),
                'Idempotency-Key': crypto.randomUUID(),
            },
            tags: {
                phase: 'booking',
            },
            responseCallback: http.expectedStatuses(201, 409),
            timeout: '120s',
        },
    );

    finishedAt.add(Date.now());

    requests.add(1);
    duration.add(response.timings.duration);

    created.add(response.status === 201 ? 1 : 0);
    conflicts.add(response.status === 409 ? 1 : 0);
    rateLimited.add(response.status === 429 ? 1 : 0);

    unexpected.add(
        response.status !== 201 && response.status !== 409 ? 1 : 0,
    );

    let invalidConflict = false;

    if (response.status === 409) {
        try {
            invalidConflict =
                response.json('title') !== 'Not Enough Seats';
        } catch (_) {
            invalidConflict = true;
        }
    }

    invalidConflicts.add(invalidConflict ? 1 : 0);
}

export function handleSummary(data) {

    const count = (name) =>
        data.metrics[name]?.values?.count || 0;

    const total = count('booking_requests');

    const firstRequest =
        data.metrics.booking_started_at?.values.min;

    const lastResponse =
        data.metrics.booking_finished_at?.values.max;

    const elapsedSeconds =
        Math.max(0.001, (lastResponse - firstRequest) / 1000);

    const latency = data.metrics.booking_duration?.values || {};

    const percent = (value) =>
        total > 0 ? (value / total) * 100 : 0;

    const report = {
        strategy: STRATEGY,
        requests: total,
        rps: total > 0 ? total / elapsedSeconds : 0,

        latency_ms: {
            p50: latency.med,
            p95: latency['p(95)'],
            p99: latency['p(99)'],
        },

        responses: {
            201: count('booking_created'),
            409: count('booking_conflicts'),
            429: count('booking_rate_limited'),
            unexpected: count('booking_unexpected'),
            invalid_conflicts: count('booking_invalid_conflicts'),
        },

        response_share_percent: {
            201: percent(count('booking_created')),
            409: percent(count('booking_conflicts')),
            429: percent(count('booking_rate_limited')),
            unexpected: percent(count('booking_unexpected')),
        },
    };

    return {
        stdout: JSON.stringify(report, null, 2) + '\n',
        [`results/${STRATEGY}.json`]:
            JSON.stringify(report, null, 2),
    };
}