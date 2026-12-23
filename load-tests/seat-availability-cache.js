import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend } from 'k6/metrics';

export const options = {
  vus: Number(__ENV.VUS || 10),
  duration: __ENV.DURATION || '30s',
};

const baseUrl = (__ENV.API_BASE_URL || 'http://localhost:8080/api/v1').replace(/\/$/, '');
const eventId = __ENV.EVENT_ID;
const cacheReadLatency = new Trend('seat_availability_read_latency', true);

export default function () {
  if (!eventId) throw new Error('Set EVENT_ID before running the cache read test');
  const started = Date.now();
  const response = http.get(`${baseUrl}/events/${eventId}/seats`, {
    tags: { workload: 'seat-read', cache_mode: __ENV.CACHE_MODE || 'unknown' },
  });
  cacheReadLatency.add(Date.now() - started);
  check(response, { 'seat availability is successful': result => result.status === 200 });
  sleep(0.1);
}
