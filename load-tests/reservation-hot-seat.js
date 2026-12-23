import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Rate } from 'k6/metrics';

export const options = {
  vus: Number(__ENV.VUS || 10),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    unexpected_errors: ['count==0'],
    unexpected_error_rate: ['rate<0.01'],
  },
};

const baseUrl = (__ENV.API_BASE_URL || 'http://localhost:8080/api/v1').replace(/\/$/, '');
const eventId = __ENV.EVENT_ID;
const seatId = __ENV.EVENT_SEAT_ID;
const tokens = (__ENV.AUTH_TOKENS || '').split(',').map(value => value.trim()).filter(Boolean);
export const successfulReservations = new Counter('successful_reservations');
export const expectedConflicts = new Counter('expected_conflicts');
export const unexpectedErrors = new Counter('unexpected_errors');
export const unexpectedErrorRate = new Rate('unexpected_error_rate');

export default function () {
  if (!eventId || !seatId || tokens.length === 0) {
    throw new Error('Set EVENT_ID, EVENT_SEAT_ID, and AUTH_TOKENS before running the hot-seat test');
  }
  const token = tokens[(__VU - 1) % tokens.length];
  const response = http.post(`${baseUrl}/events/${eventId}/holds`, JSON.stringify({ eventSeatIds: [seatId] }), {
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      'Idempotency-Key': `k6-${__VU}-${__ITER}-${Date.now()}`,
    },
    tags: { workload: 'hot-seat' },
  });
  const valid = check(response, { 'reservation response is expected': result => result.status === 201 || result.status === 409 });
  if (response.status === 201) successfulReservations.add(1);
  else if (response.status === 409) expectedConflicts.add(1);
  else { unexpectedErrors.add(1); unexpectedErrorRate.add(1); }
  if (!valid) unexpectedErrorRate.add(1);
  sleep(0.1);
}
