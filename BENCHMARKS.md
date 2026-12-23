# ReserveFlow Benchmarks

## Status

No benchmark result numbers are recorded yet. The repository now contains reproducible test harnesses, but this agent environment cannot execute the full benchmark stack because `k6` is not installed, Playwright/Vitest dependencies are not installed in the current frontend `node_modules`, and Maven dependency resolution previously failed because Maven Central was unreachable. This document intentionally does not invent, extrapolate, or estimate throughput or latency.

## Intended test environment

Record these values before a benchmark run:

| Field | Value |
|---|---|
| Date/time | Not run |
| Machine / CPU | Not recorded |
| Memory | Not recorded |
| OS | macOS, exact version not recorded |
| Java | 21.0.6 LTS detected |
| Maven | 3.9.9 detected |
| Node.js | 24.8.0 detected |
| Docker / Compose | Docker Desktop expected; runtime not accessed by this agent |
| PostgreSQL | 16-alpine Compose/Testcontainers image |
| Redis | 7-alpine Compose/Testcontainers image |
| Dataset | Flyway seed: 2 venues, 3 events, 60 event-seat inventory rows |
| Backend commit/config | Record before running |

## Test suites

### Backend unit and integration tests

The backend contains JUnit tests for token behavior, reservation state transitions, schema/migrations, API authentication and authorization, PostgreSQL Testcontainers, cache invalidation, expiration, WebSocket publication, Redis rate-limit failure, and reservation concurrency.

```bash
cd backend
mvn test
```

The concurrency integration suite should be run against a clean PostgreSQL container/database. It simulates multiple service threads competing for one seat, concurrent idempotent retries, cancellation races, and confirmation conflicts.

### Frontend unit tests

```bash
cd frontend
npm install
npm test
```

The current critical interaction test covers accessible seat selection. Expand this suite with countdown expiry, conflict recovery, and authentication form tests as the UI stabilizes.

### Playwright end-to-end tests

Start PostgreSQL, Redis, the Spring Boot backend, and Vite first. The tests use real APIs and do not mock reservations.

```bash
docker compose up -d
cd backend && mvn spring-boot:run
cd ../frontend && npm install
npm run dev

# In another terminal
cd frontend
npx playwright install chromium
npm run test:e2e
```

The second test creates a unique account and places a real hold. Run against a disposable local database or clean up the resulting reservation afterward.

### k6 API load tests

Prepare one fresh hot-seat event-seat row and one bearer token per VU. The hot-seat test intentionally targets one inventory row so every successful `201` after the first is a double-booking observation. The expected result is one successful hold and the remainder `409 Conflict` responses.

```bash
brew install k6

EVENT_ID=<seed-event-id> \
EVENT_SEAT_ID=<event-seat-id> \
AUTH_TOKENS=<token-1,token-2,...> \
VUS=10 DURATION=60s \
k6 run load-tests/reservation-hot-seat.js
```

Repeat with `VUS=100`, `VUS=500`, and `VUS=1000` only if local CPU, memory, and database capacity remain stable. Use a fresh inventory row/database between hot-seat runs. Capture the k6 summary JSON or terminal output with each run.

For cache comparison, run the same repeated seat-read workload twice with identical hardware and data:

```bash
EVENT_ID=<seed-event-id> VUS=100 DURATION=60s CACHE_MODE=enabled \
k6 run load-tests/seat-availability-cache.js

RESERVEFLOW_CACHE_ENABLED=false \
EVENT_ID=<seed-event-id> VUS=100 DURATION=60s CACHE_MODE=disabled \
k6 run load-tests/seat-availability-cache.js
```

The cache test compares request latency distributions. It does not claim an internal Redis hit ratio because the current API does not expose cache hit counters.

## Results table

Populate this table only from captured tool output. `RPS` and latency percentiles should come from k6; reservation counts and conflict counts should come from its custom metrics; double-booking count is `max(0, successful_reservations - 1)` in the single-seat workload.

| Workload | Cache | VUs | Duration | RPS | Avg ms | p50 ms | p95 ms | p99 ms | Successful reservations | Expected conflicts | Double-booking count | Unexpected error rate | Notes |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| Hot seat | enabled | 10 | not run | — | — | — | — | — | — | — | — | — | — |
| Hot seat | enabled | 100 | not run | — | — | — | — | — | — | — | — | — | — |
| Hot seat | enabled | 500 | not run | — | — | — | — | — | — | — | — | — | — |
| Hot seat | enabled | 1,000 | not run | — | — | — | — | — | — | — | — | — | — |
| Seat reads | enabled | 10 | not run | — | — | — | — | — | n/a | n/a | n/a | — | — |
| Seat reads | disabled | 10 | not run | — | — | — | — | — | n/a | n/a | n/a | — | — |
| Seat reads | enabled | 100 | not run | — | — | — | — | — | n/a | n/a | n/a | — | — |
| Seat reads | disabled | 100 | not run | — | — | — | — | — | n/a | n/a | n/a | — | — |

## Bottleneck analysis plan

After actual runs, inspect database CPU/connection saturation, PostgreSQL lock waits, Redis latency, JVM memory/GC, HTTP thread pools, and WebSocket delivery errors. The first justified optimizations should be query/index fixes, bounded connection pools, cache-key/TTL tuning, and reducing unnecessary payloads. Do not add more infrastructure or claim a capacity target from one laptop run.
