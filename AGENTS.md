# ReserveFlow Development Conventions

## Project shape

ReserveFlow is a modular monolith: one Spring Boot backend, one React/Vite frontend, PostgreSQL as the source of truth, Redis for cache/rate limiting, and WebSockets for committed availability notifications. Do not introduce microservices, queues, or additional infrastructure without updating `PLAN.md` and obtaining approval.

## Repository rules

- Keep backend code under `backend/`, frontend code under `frontend/`, database seed assets under `database/`, and performance scripts under `load-tests/`.
- Organize backend code by domain module (`auth`, `events`, `seats`, `reservations`, `admin`) with small shared infrastructure in `shared`.
- Keep controllers thin. Put business rules and transaction boundaries in application services.
- Use DTOs at API boundaries; do not expose persistence entities directly.
- PostgreSQL is authoritative for inventory ownership and reservation correctness. Redis must never be the only protection against double-booking.
- Use Flyway migrations for schema changes; do not rely on ad-hoc database state.
- Keep configuration in environment variables or profile configuration. Never commit credentials, tokens, private keys, or personal data.
- Keep changes focused and update `PLAN.md` when an approved architectural decision changes.

## Backend conventions

- Use Java 21 language features conservatively and format code consistently.
- Use UUID identifiers, UTC timestamps, explicit validation, and structured error responses.
- Use `@Transactional` around complete reservation state transitions.
- Lock requested `event_seats` in deterministic ID order for concurrency-sensitive operations.
- Enforce invariants in PostgreSQL constraints as well as application code.
- Treat WebSocket messages as notifications, not authoritative ownership. Clients must refetch after reconnect or a version gap.
- Never log passwords, tokens, database credentials, or full idempotency response bodies.

## Frontend conventions

- Use TypeScript strictly; avoid `any` unless documented and unavoidable.
- Keep API calls in `src/lib` or feature-specific API modules, not scattered through presentational components.
- Make server-confirmed state distinct from local seat selection.
- Provide loading, empty, error, retry, and keyboard-accessible interaction states.
- Read API and WebSocket URLs from Vite environment variables.

## Testing requirements

- Every reservation state transition needs unit coverage for success, conflict, expiration, cancellation, authorization, and idempotent replay.
- Integration tests must run against PostgreSQL and Redis using Testcontainers and real migrations.
- Concurrency tests must prove that simultaneous attempts cannot double-book a seat and that multi-seat requests are all-or-nothing.
- Tests must be deterministic where possible; use an injectable clock for expiration logic.
- Run backend tests with Maven and frontend lint/build/tests with npm before submitting a change.
- Performance claims must include the dataset, concurrency, environment, latency percentiles, throughput, and limitations.

## Development commands

```bash
# Infrastructure
docker compose up -d
docker compose ps

# Backend
cd backend
mvn spring-boot:run
mvn test

# Frontend
cd frontend
npm install
npm run dev
npm run build
```

If Docker is unavailable, install Docker Desktop or another compatible Docker runtime before attempting the local database verification. Do not substitute an untracked local database for the documented setup without recording the deviation.
