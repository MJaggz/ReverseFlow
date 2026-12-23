# ReserveFlow load tests

These scripts use real HTTP APIs and do not mock reservation behavior.

The hot-seat test requires a fresh/known inventory row and one bearer token per virtual user:

```bash
EVENT_ID=<seed-event-uuid> \
EVENT_SEAT_ID=<event-seat-uuid> \
AUTH_TOKENS=<token-1,token-2,...> \
VUS=100 DURATION=60s \
k6 run load-tests/reservation-hot-seat.js
```

Run the cache comparison against the same event and hardware with Redis enabled and disabled:

```bash
EVENT_ID=<seed-event-uuid> VUS=100 DURATION=60s CACHE_MODE=enabled \
k6 run load-tests/seat-availability-cache.js

cd backend && RESERVEFLOW_CACHE_ENABLED=false mvn spring-boot:run
EVENT_ID=<seed-event-uuid> VUS=100 DURATION=60s CACHE_MODE=disabled \
k6 run load-tests/seat-availability-cache.js
```

Use a fresh database or cancel/reset the hot-seat winner between runs. Do not combine result files from different machines or datasets.
