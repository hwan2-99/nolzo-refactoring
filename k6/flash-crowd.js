import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://springboot:8080';
const HEALTH_URL = __ENV.HEALTH_URL || `${BASE_URL}/actuator/health`;
const VIEW_BASE_URL = __ENV.VIEW_BASE_URL || BASE_URL;
const EVENT_ID = __ENV.EVENT_ID || '1';

// 장기 목표는 TPS가 아니라 동시 사용자 수다. 이 스크립트는 그에 필요한 목표 TPS를 별도로 검증한다.
const GOAL_CONCURRENT_USERS = 10_000_000;
const RUN_TPS = Number(__ENV.RUN_TPS || 100);
const START_TPS = Number(__ENV.START_TPS || Math.max(1, Math.floor(RUN_TPS / 10)));
const HOT_EVENT_RATIO = Number(__ENV.HOT_EVENT_RATIO || 0.9);
const VIEW_RECORD_RATIO = Number(__ENV.VIEW_RECORD_RATIO || 0);
const PRE_ALLOCATED_VUS = Number(__ENV.PRE_ALLOCATED_VUS || Math.max(20, Math.ceil(RUN_TPS / 2)));
const MAX_VUS = Number(__ENV.MAX_VUS || Math.max(100, RUN_TPS * 2));
const RAMP_DURATION = __ENV.RAMP_DURATION || '30s';
const HOLD_DURATION = __ENV.HOLD_DURATION || '60s';
const COOLDOWN_DURATION = __ENV.COOLDOWN_DURATION || '10s';

if (!Number.isFinite(RUN_TPS) || RUN_TPS <= 0) {
    throw new Error(`RUN_TPS must be a positive number: ${RUN_TPS}`);
}

if (HOT_EVENT_RATIO < 0 || HOT_EVENT_RATIO > 1) {
    throw new Error(`HOT_EVENT_RATIO must be between 0 and 1: ${HOT_EVENT_RATIO}`);
}

if (VIEW_RECORD_RATIO < 0 || VIEW_RECORD_RATIO > 1) {
    throw new Error(`VIEW_RECORD_RATIO must be between 0 and 1: ${VIEW_RECORD_RATIO}`);
}

if (RUN_TPS > 100_000 && __ENV.ALLOW_EXTREME_LOAD !== 'true') {
    throw new Error(
        'RUN_TPS above 100,000 requires distributed load generators and ALLOW_EXTREME_LOAD=true',
    );
}

export const options = {
    // 부하 발생기와 서버가 같은 호스트를 사용하므로 응답 본문 보관 비용을 제거한다.
    // 서버는 기존과 동일하게 전체 응답을 전송하며 상태와 Content-Type은 계속 검증한다.
    discardResponseBodies: true,
    scenarios: {
        concert_open_flash_crowd: {
            executor: 'ramping-arrival-rate',
            startRate: START_TPS,
            timeUnit: '1s',
            preAllocatedVUs: PRE_ALLOCATED_VUS,
            maxVUs: MAX_VUS,
            stages: [
                { duration: RAMP_DURATION, target: RUN_TPS },
                { duration: HOLD_DURATION, target: RUN_TPS },
                { duration: COOLDOWN_DURATION, target: 0 },
            ],
            tags: {
                test_scenario: 'concert_open_flash_crowd',
                goal_concurrent_users: String(GOAL_CONCURRENT_USERS),
            },
        },
    },
    thresholds: {
        checks: ['rate>0.999'],
        http_req_failed: ['rate<0.001'],
        http_req_duration: ['p(95)<500', 'p(99)<1000'],
        'http_req_duration{endpoint:main}': ['p(95)<500'],
        'http_req_duration{endpoint:hot_event}': ['p(95)<500'],
        'http_req_duration{endpoint:view_record}': ['p(95)<500'],
        dropped_iterations: ['count==0'],
    },
};

export function setup() {
    const health = http.get(HEALTH_URL, { responseType: 'text' });
    const event = http.get(`${BASE_URL}/event/${EVENT_ID}`);

    if (health.status !== 200 || health.json('status') !== 'UP') {
        throw new Error(`Application is not healthy: HTTP ${health.status}`);
    }

    if (event.status !== 200) {
        throw new Error(`Hot event ${EVENT_ID} is unavailable: HTTP ${event.status}`);
    }
}

export default function () {
    const hotEventRequest = Math.random() < HOT_EVENT_RATIO;
    const endpoint = hotEventRequest ? 'hot_event' : 'main';
    const path = hotEventRequest ? `/event/${EVENT_ID}` : '/event';

    const response = http.get(`${BASE_URL}${path}`, {
        tags: { endpoint },
        timeout: '10s',
    });

    check(response, {
        'status is 200': (res) => res.status === 200,
        'response is JSON': (res) =>
            (res.headers['Content-Type'] || '').includes('application/json'),
        'response is edge cacheable': (res) =>
            (res.headers['Cache-Control'] || '').includes('public'),
    });

    if (hotEventRequest && Math.random() < VIEW_RECORD_RATIO) {
        const viewResponse = http.post(`${VIEW_BASE_URL}/event/${EVENT_ID}/views`, null, {
            tags: { endpoint: 'view_record' },
            timeout: '10s',
        });

        check(viewResponse, {
            'view record is accepted': (res) => res.status === 202,
            'view record is not cacheable': (res) =>
                (res.headers['Cache-Control'] || '').includes('no-store'),
        });
    }
}
