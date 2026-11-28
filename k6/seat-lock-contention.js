import http from 'k6/http';
import { check } from 'k6';
import { Counter, Trend } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const EVENT_ID = Number(__ENV.EVENT_ID);
const SEAT_ID = Number(__ENV.SEAT_ID);
const SEAT_PRICE = Number(__ENV.SEAT_PRICE || 150000);
const SEAT_COUNT = Number(__ENV.SEAT_COUNT || 1);
const CONCURRENT_USERS = Number(__ENV.CONCURRENT_USERS || 100);
const EXPECTED_SUCCESSES = Number(__ENV.EXPECTED_SUCCESSES || SEAT_COUNT);
const TEST_EMAIL = __ENV.TEST_EMAIL;
const TEST_PASSWORD = __ENV.TEST_PASSWORD;
const UNIQUE_USERS = __ENV.UNIQUE_USERS === 'true';
const USER_ID_START = Number(__ENV.USER_ID_START || 1);
const LOGIN_BATCH_SIZE = Number(__ENV.LOGIN_BATCH_SIZE || 100);

const reservationSucceeded = new Counter('reservation_succeeded');
const reservationRejected = new Counter('reservation_rejected');
const reservationUnexpected = new Counter('reservation_unexpected');
const reservationDuration = new Trend('reservation_duration', true);

for (const [name, value] of Object.entries({
    EVENT_ID,
    SEAT_ID,
    SEAT_COUNT,
    CONCURRENT_USERS,
    EXPECTED_SUCCESSES,
})) {
    if (!Number.isInteger(value) || value <= 0) {
        throw new Error(`${name} must be a positive integer: ${value}`);
    }
}

if (!TEST_PASSWORD || (!UNIQUE_USERS && !TEST_EMAIL)) {
    throw new Error('TEST_PASSWORD and either TEST_EMAIL or UNIQUE_USERS=true are required');
}

export const options = {
    discardResponseBodies: true,
    batchPerHost: LOGIN_BATCH_SIZE,
    scenarios: {
        same_seat_contention: {
            executor: 'per-vu-iterations',
            vus: CONCURRENT_USERS,
            iterations: 1,
            maxDuration: '2m',
            gracefulStop: '0s',
        },
    },
    thresholds: {
        reservation_succeeded: [`count==${EXPECTED_SUCCESSES}`],
        reservation_unexpected: ['count==0'],
    },
};

export function setup() {
    if (!UNIQUE_USERS) {
        return { accessToken: login(TEST_EMAIL) };
    }

    const accessTokens = [];
    for (let offset = 0; offset < CONCURRENT_USERS; offset += LOGIN_BATCH_SIZE) {
        const batchSize = Math.min(LOGIN_BATCH_SIZE, CONCURRENT_USERS - offset);
        const requests = Array.from({ length: batchSize }, (_, index) => {
            const memberId = USER_ID_START + offset + index;
            return {
                method: 'POST',
                url: `${BASE_URL}/auth/login`,
                body: JSON.stringify({
                    email: `${memberId}@example.com`,
                    password: TEST_PASSWORD,
                }),
                params: {
                    headers: { 'Content-Type': 'application/json' },
                    responseType: 'text',
                    tags: { endpoint: 'login-setup' },
                },
            };
        });

        for (const response of http.batch(requests)) {
            if (response.status !== 200) {
                throw new Error(`Login failed during setup: HTTP ${response.status}`);
            }
            accessTokens.push(response.json('accessToken'));
        }
    }

    return { accessTokens };
}

export default function (data) {
    const accessToken = UNIQUE_USERS ? data.accessTokens[__VU - 1] : data.accessToken;
    const seatId = SEAT_ID + ((__VU - 1) % SEAT_COUNT);
    const response = http.post(
        `${BASE_URL}/reservations`,
        JSON.stringify({
            eventId: EVENT_ID,
            seats: [{ id: seatId, price: SEAT_PRICE }],
        }),
        {
            headers: {
                Authorization: `Bearer ${accessToken}`,
                'Content-Type': 'application/json',
                'Idempotency-Key': `seat-lock-${seatId}-${__VU}-${Date.now()}`,
            },
            tags: {
                endpoint: 'reservation',
                contention: SEAT_COUNT === 1 ? 'same-seat' : 'distributed-seats',
            },
            timeout: '40s',
        },
    );

    reservationDuration.add(response.timings.duration);

    if (response.status === 200) {
        reservationSucceeded.add(1);
    } else if (response.status === 400 || response.status === 409 || response.status === 500) {
        reservationRejected.add(1);
    } else {
        reservationUnexpected.add(1);
    }

    check(response, {
        'reservation result is returned': (res) =>
            res.status === 200 || res.status === 400 || res.status === 409 || res.status === 500,
    });
}

function login(email) {
    const response = http.post(
        `${BASE_URL}/auth/login`,
        JSON.stringify({ email, password: TEST_PASSWORD }),
        { headers: { 'Content-Type': 'application/json' }, responseType: 'text' },
    );

    if (response.status !== 200) {
        throw new Error(`Login failed: HTTP ${response.status}`);
    }

    return response.json('accessToken');
}
