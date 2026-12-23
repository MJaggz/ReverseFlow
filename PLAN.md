# ReserveFlow Implementation Plan

## 1. Project summary

ReserveFlow is a production-inspired resource reservation platform for browsing events, inspecting seat availability, placing short-lived seat holds, confirming reservations, and cancelling reservations. Its central learning objective is demonstrating safe state transitions under concurrent requests, especially preventing two users from successfully reserving the same seat.

The project should remain achievable for one undergraduate developer. The recommended shape is a modular monolith: one Spring Boot application, one React application, PostgreSQL as the source of truth, Redis for narrowly scoped caching/rate limiting, and WebSockets for availability notifications. This provides realistic engineering challenges without the operational cost of microservices.

## 2. Current repository assessment

The repository is empty at planning time. It contains no application code, build configuration, database migrations, CI configuration, tests, Docker files, or documentation. Therefore, this plan establishes the initial conventions and proposed directory structure rather than adapting an existing implementation.

## 3. Scope and requirements

### MVP functional requirements

1. Users can register, log in, and log out using token-based authentication.
2. Authenticated users can browse upcoming events with pagination and basic filtering.
3. Users can view an event's venue and seat map, including each seat's current availability.
4. A user can request one or more available seats using an idempotency key.
5. A successful request creates a temporary hold with a configurable expiration, initially 5 minutes.
6. A user can confirm an active hold, creating a reservation.
7. A user can cancel an active reservation subject to the configured cancellation policy.
8. Expired holds become available automatically and cannot be confirmed after expiration.
9. Concurrent requests cannot create two active holds or reservations for the same event seat.
10. Clients receive real-time seat availability changes for an event while viewing its seat map.
11. Repeating an idempotent request returns the original result rather than creating another hold or charging/repeating a side effect.
12. Users can view their own active and historical reservations.
13. Basic administrative seed data can create events, venues, sections, and seats for demonstration.

### MVP non-functional requirements

- Correctness: the database is the authoritative source for seat ownership and reservation state.
- Consistency: all seat state transitions are transactional and have explicit legal-state rules.
- Security: passwords are hashed; protected endpoints require authentication; users can access only their own reservations.
- Performance target: under a local Docker Compose environment, the API should sustain at least 100 reservation attempts per second against a small test event while preserving correctness. The target is a benchmark goal, not a production SLA.
- Reliability: an expired hold must not remain bookable indefinitely because a background worker was delayed.
- Observability: structured logs include request ID, user ID when available, event ID, seat IDs, idempotency key, outcome, and duration without logging secrets.
- Maintainability: business rules live in application services, not controllers; database changes are versioned migrations; public APIs are documented with OpenAPI.
- Reproducibility: a new developer can start the stack with Docker Compose and run tests from documented commands.
- Accessibility: the React UI supports keyboard navigation, visible focus, semantic labels, and meaningful loading/error states.

### Stretch goals

- Refresh tokens and session/device management.
- Organizer/admin UI for event and seat-map management.
- Multiple price tiers, promo codes, taxes, and payment-provider integration using a fake payment adapter.
- Waiting room or queueing for unusually hot events.
- Redis-backed distributed WebSocket fan-out for multiple application instances.
- Outbox pattern for durable event publication and replay.
- Reservation email notifications.
- Search, analytics dashboard, seat-map zooming, and event recommendations.
- Kubernetes deployment, cloud infrastructure, and horizontal autoscaling.
- Formal load testing at larger scale and fault-injection testing.

Stretch goals should not be started until the MVP has passing integration and concurrency tests.

## 4. Proposed architecture

### Logical architecture

```text
React + TypeScript + Vite
        | REST / WebSocket
Spring Boot modular monolith
  auth | events | seats | reservations | admin
        | JDBC/JPA transactions
PostgreSQL (system of record)
        | cache + rate-limit counters
Redis (optimization and coordination support)
```

The backend should be organized by domain module rather than by technical layer alone. Each module can contain its controller, application service, domain model, repository, and DTOs. Shared infrastructure should be small and explicit.

PostgreSQL owns event, seat, hold, reservation, user, and idempotency data. Redis may cache read-heavy event/seat-map responses and hold short-lived rate-limit counters, but a Redis failure must not allow double-booking. WebSocket messages are notifications of committed database changes; clients must refetch or reconcile with the REST API when they connect or receive a version gap.

### Important tradeoffs

- **Modular monolith vs. microservices:** choose the monolith. It is easier to test transaction boundaries, run locally, and explain in an undergraduate portfolio. The module boundaries can later become extraction seams.
- **PostgreSQL locking vs. Redis locks:** choose PostgreSQL as the correctness mechanism. Redis locks add failure modes and do not replace a database constraint. Redis can improve throughput or coordinate non-critical work later.
- **JPA/Hibernate vs. SQL-first data access:** use Spring Data JPA for ordinary aggregates and explicit native SQL for the seat-claim operation if needed. The concurrency-critical query must be easy to inspect and test; do not hide it behind incidental ORM behavior.
- **WebSocket truth vs. database truth:** WebSockets only broadcast changes. A client must never treat an unverified message as ownership of a seat.
- **Scheduled expiration vs. request-time expiration:** use both. A scheduled job cleans up expired holds, while every confirm/availability/claim path checks `expires_at` so correctness does not depend on job timing.
- **JWT vs. server sessions:** use short-lived access tokens for a simple frontend/API split. Refresh tokens are stretch scope unless the initial authentication design requires them.

## 5. Proposed repository structure

```text
reserve-flow/
├── backend/
│   ├── pom.xml
│   ├── src/main/java/com/reserveflow/
│   │   ├── ReserveFlowApplication.java
│   │   ├── auth/
│   │   ├── events/
│   │   ├── seats/
│   │   ├── reservations/
│   │   ├── admin/
│   │   └── shared/              # security, errors, config, clock, IDs
│   └── src/test/java/...        # unit and Spring integration tests
├── frontend/
│   ├── package.json
│   ├── vite.config.ts
│   └── src/
│       ├── app/
│       ├── features/events/
│       ├── features/reservations/
│       ├── components/
│       └── lib/                 # API client, auth, websocket client
├── database/
│   └── seed/                    # optional demo seed data
├── load-tests/                  # k6 or equivalent benchmark scripts
├── .github/workflows/ci.yml
├── docker-compose.yml
├── .env.example
├── README.md
└── PLAN.md
```

The exact package names can change during implementation, but the domain boundaries should remain stable.

## 6. Database schema

Use PostgreSQL with UUID primary keys, UTC timestamps, foreign keys, indexes, and Flyway migrations. Keep money as integer minor units if pricing is introduced.

### Core tables

- `users`: `id`, `email` unique, `password_hash`, `role`, `created_at`, `updated_at`.
- `venues`: `id`, `name`, `timezone`, `created_at`.
- `seats`: `id`, `venue_id`, `section`, `row_label`, `seat_number`, optional `x/y` map coordinates; unique `(venue_id, section, row_label, seat_number)`.
- `events`: `id`, `venue_id`, `name`, `description`, `starts_at`, `ends_at`, `status`, `created_at`; index `(starts_at, status)`.
- `event_seats`: `id`, `event_id`, `seat_id`, `price_minor`, `state`, `version`; unique `(event_id, seat_id)`. This is the event-specific inventory row and should be the row locked during claims.
- `holds`: `id`, `user_id`, `event_id`, `status`, `expires_at`, `created_at`, `confirmed_at`, `cancelled_at`; index `(status, expires_at)`.
- `hold_seats`: `hold_id`, `event_seat_id`, with a unique `event_seat_id` constraint for active ownership enforcement. If historical records are retained, enforce uniqueness through an active-state strategy or make the current owner explicit on `event_seats`.
- `reservations`: `id`, `user_id`, `event_id`, `status`, `created_at`, `cancelled_at`, `confirmation_reference`; index `(user_id, created_at)`.
- `reservation_seats`: `reservation_id`, `event_seat_id`, `price_minor`; unique `event_seat_id` for active reservations, using the same ownership design as above.
- `idempotency_keys`: `user_id`, `key`, `request_fingerprint`, `status`, `response_code`, `response_body`, `created_at`, `expires_at`; primary/unique key `(user_id, key)`.

Two viable inventory designs require an early decision. The simpler MVP design uses one `event_seats.state` plus `hold_id`/`reservation_id` ownership fields and database constraints. A more normalized design keeps hold and reservation join tables and derives current state. The recommended design is the simpler explicit current-owner model, with immutable history represented by hold/reservation records; it reduces query complexity and makes the locking row obvious.

## 7. Reservation lifecycle

```text
AVAILABLE
   | successful claim transaction
HELD -- expiration/cancel --> AVAILABLE
HELD -- confirm --> CONFIRMED -- cancel --> CANCELLED
```

1. The client generates an idempotency key for a user action and sends the requested event seats.
2. The API authenticates the user, validates the event and seat IDs, and checks the request fingerprint for an existing idempotency record.
3. A transaction locks the relevant `event_seats` rows in deterministic seat-ID order, treats expired holds as available, and verifies every requested seat is claimable.
4. If any seat is unavailable, the transaction rolls back and returns a conflict response identifying current availability. No partial hold is created.
5. If all seats are available, the transaction creates one hold, assigns all seats to it, stores the idempotency result, and commits.
6. After commit, the service publishes an availability-change notification. Notification failure must not roll back the reservation transaction.
7. Confirmation repeats ownership and expiry validation in a transaction, marks the hold confirmed, creates a reservation, and clears temporary hold state.
8. Cancellation is idempotent where practical: cancelling an already-cancelled reservation returns its current state; cancelling another user’s reservation returns not found/forbidden without leaking ownership details.
9. A scheduled cleanup job processes expired holds in small batches. Request-time checks remain mandatory.

## 8. Concurrency and correctness strategy

The critical invariant is: for a given `event_id` and `seat_id`, at most one active hold or confirmed reservation exists.

Recommended claim algorithm:

1. Start a PostgreSQL transaction.
2. Select the requested `event_seats` rows `FOR UPDATE`, ordered by `event_seat_id` to reduce deadlock risk.
3. For each row, atomically consider an expired hold releasable; otherwise reject a non-available state.
4. Require all requested rows to be claimable before changing any row.
5. Create the hold, update all inventory rows, and insert the idempotency record in the same transaction.
6. Commit, then publish a WebSocket event containing event ID, affected seat IDs, new public state, and an inventory version/timestamp.

Database constraints remain the final defense against application bugs. Add integration tests that intentionally start many transactions at once and assert exactly one winner per seat. Use a short lock timeout or sensible transaction timeout to avoid an unbounded queue under load, returning a retryable conflict/temporary failure where appropriate.

Rate limiting should be applied at the API boundary by authenticated user and IP, with Redis counters and TTLs. It protects the service from abuse but is not part of the booking correctness proof.

## 9. API design

Use `/api/v1`, JSON, ISO-8601 UTC timestamps, consistent error objects, and OpenAPI documentation. Suggested endpoints:

### Authentication

- `POST /api/v1/auth/register` — create a user.
- `POST /api/v1/auth/login` — return access token and user summary.
- `POST /api/v1/auth/logout` — invalidate server-side refresh state if refresh tokens are adopted; otherwise document client token removal.
- `GET /api/v1/me` — return current user.

### Events and availability

- `GET /api/v1/events?from=&to=&page=&size=` — browse events.
- `GET /api/v1/events/{eventId}` — event details.
- `GET /api/v1/events/{eventId}/seats` — seat map and public availability; cacheable for a short TTL with explicit invalidation/versioning.

### Reservations

- `POST /api/v1/events/{eventId}/holds` — create a hold; requires `Idempotency-Key`; body includes seat IDs; returns hold and expiration.
- `GET /api/v1/holds/{holdId}` — inspect the caller’s hold.
- `POST /api/v1/holds/{holdId}/confirm` — convert a valid hold to a reservation.
- `DELETE /api/v1/holds/{holdId}` — release a hold.
- `GET /api/v1/reservations` — list the caller’s reservations.
- `GET /api/v1/reservations/{reservationId}` — inspect one caller-owned reservation.
- `POST /api/v1/reservations/{reservationId}/cancel` — cancel a reservation.

Expected status conventions include `201` for a new hold/reservation, `200` for idempotent replay, `400` for malformed input, `401/403` for auth failures, `404` for inaccessible resources, `409` for seat conflicts, `410` for expired holds where useful, and `429` for rate limits.

### WebSocket

Connect to `/ws`, authenticate during the handshake, and subscribe to an event topic such as `/topic/events/{eventId}/availability`. Messages should be small, versioned, and non-authoritative. On reconnect, the frontend fetches the complete seat state.

## 10. Frontend plan

MVP screens:

- Event list with loading, empty, pagination, and error states.
- Event detail with accessible seat map, legend, selected seats, hold countdown, and conflict recovery.
- Login/register forms.
- Reservation confirmation and reservation history.

The client should use a typed API layer generated from or aligned with OpenAPI, a small query/cache library only if justified by actual complexity, and a WebSocket hook with reconnect/backoff. Seat selection must be optimistic only for local selection; server-confirmed hold state controls whether a seat is actually held.

## 11. Testing strategy

### Unit tests

- Reservation state-transition rules, expiration decisions, cancellation policy, and idempotency behavior.
- Validation and authorization rules.
- Service behavior for success, conflict, expiration, replay, and partial-input failures.
- Frontend components for seat selection, countdown expiry, error states, and accessibility basics.

### Integration tests

Use Testcontainers to run PostgreSQL and Redis. Apply real Flyway migrations and exercise HTTP endpoints against the application context. Cover authentication, event/seat reads, hold/confirm/cancel flows, expiration, ownership, idempotent retries, rate limiting, and cache invalidation.

### Concurrency tests

- Start 20–100 simultaneous hold attempts for the same seat and assert one success, all others conflict or replay the same idempotent result.
- Start simultaneous attempts for overlapping multi-seat requests and assert no partial ownership.
- Confirm and expiration cleanup concurrently and assert one legal final state.
- Repeat tests with shuffled seat order to expose deadlocks.
- Verify database constraints still protect correctness if the service is invoked through multiple application threads.

### End-to-end and performance tests

Use a browser-level smoke suite for the main user journey. Add a k6 or equivalent script for event browsing and hot-seat contention. Record throughput, p50/p95/p99 latency, conflict rate, database lock waits, and error rate. Benchmark against a fixed seed dataset and document hardware/container settings so results are comparable.

## 12. Implementation phases

1. **Foundation:** initialize backend/frontend projects, Docker Compose for PostgreSQL and Redis, formatting/linting, environment configuration, README commands, and CI skeleton.
2. **Data model:** Flyway migrations, seed data, event and seat read APIs, repository tests.
3. **Authentication:** users, password hashing, login, token validation, protected routes, authorization tests.
4. **Reservation core:** hold, confirm, cancel, expiration, idempotency, transaction boundaries, and database constraints.
5. **Concurrency hardening:** lock-based claim algorithm, conflict responses, deterministic lock order, Testcontainers race tests, and metrics/logging.
6. **Frontend MVP:** event browsing, seat map, authentication, hold countdown, confirmation, cancellation, and reservation history.
7. **Redis/WebSockets:** cache safe read paths, rate limiting, committed-change notifications, reconnect/refetch behavior.
8. **Quality and delivery:** OpenAPI, accessibility pass, performance benchmark, CI coverage, Docker production-like profile, and final documentation.
9. **Optional stretch:** select only after MVP acceptance; prefer one substantial extension over several incomplete ones.

## 13. Acceptance criteria

The MVP is complete when:

- A clean checkout starts with documented Docker Compose commands.
- A user can register/login, browse an event, select seats, obtain a timed hold, confirm it, and view/cancel the resulting reservation.
- An expired hold cannot be confirmed and its seats become available again.
- Replaying the same hold request with the same user and idempotency key returns the original result without duplicate ownership.
- Concurrent tests prove that no seat is double-booked, no multi-seat hold is partially created, and confirm/expire races produce one valid outcome.
- Unauthorized users cannot inspect or mutate another user’s holds/reservations.
- WebSocket updates are visible to another viewing client, and reconnecting clients recover by fetching authoritative state.
- Redis being unavailable does not permit double-booking; the application degrades by bypassing cache/rate-limit functionality according to a documented policy.
- CI runs formatting/linting, unit tests, integration tests, and a reproducible build.
- A benchmark report records the agreed contention scenario and results.

## 14. Dependencies and tooling

Keep the dependency set deliberately small:

- Java 21 LTS, Spring Boot 3.x, Spring Web, Spring Security, validation, WebSocket, Actuator, and Spring Data JPA/JDBC.
- PostgreSQL 16 and Redis 7 via Docker Compose.
- Flyway for migrations.
- JUnit 5, AssertJ, Testcontainers, and possibly Awaitility for concurrency/eventual assertions.
- React, TypeScript, Vite, a minimal router, and a small HTTP client. Add a data-fetching library only if the UI’s cache/invalidation needs justify it.
- ESLint, Prettier, and a browser test tool only for the end-to-end smoke path.
- GitHub Actions for build/test; k6 or an equivalent tool for load tests.

Pin major versions and document the selected versions in the build files once implementation begins.

## 15. Risks and mitigations

- **Double-booking from incorrect transaction scope:** keep claim, ownership update, and idempotency write in one transaction; prove behavior with race tests and constraints.
- **Stale Redis availability:** use short TTLs and explicit invalidation, but always validate claims in PostgreSQL.
- **WebSocket messages lost or reordered:** include a version and refetch on reconnect or detected gaps.
- **Expiration race:** check expiration under lock during every claim/confirm and let cleanup be best-effort.
- **Idempotency key misuse:** bind keys to the authenticated user and request fingerprint; reject reuse with a different body.
- **Deadlocks under multi-seat claims:** lock rows in deterministic order and test shuffled requests.
- **Scope creep into payments/admin/cloud deployment:** keep those behind stretch-goal gates.
- **Overly abstract architecture:** prefer straightforward modules and explicit SQL for the critical path over generic frameworks.
- **Weak benchmark conclusions:** fix dataset, concurrency, machine, and measured metrics; report limitations rather than presenting local numbers as production capacity.

## 16. Decisions requiring approval

The following defaults are recommended, but should be confirmed before implementation:

1. **Authentication:** short-lived JWT access tokens only for MVP, or access plus refresh tokens?
2. **Inventory model:** explicit current ownership fields on `event_seats` (recommended) or fully normalized hold/reservation join tables?
3. **Hold duration:** 5 minutes by default, configurable per event or globally?
4. **Cancellation policy:** allow cancellation until the event starts, or use a fixed cutoff/window?
5. **Admin scope:** seed data only for MVP, or include a protected admin CRUD API?
6. **Performance target:** accept the local target of 100 reservation attempts/second, or define a different benchmark and dataset?
7. **Frontend state tooling:** keep dependencies minimal with a custom typed API/cache layer, or approve a query library such as TanStack Query?

Unless changed, implementation should proceed with the recommended defaults stated above and treat payments, advanced administration, distributed deployment, and durable event delivery as stretch goals.

## 17. Initial setup progress

### Completed

- Inspected the repository; it contained only the original plan before setup work.
- Added the Maven Spring Boot backend skeleton using Java 21 and Spring Boot 3.5.6.
- Added the React, TypeScript, and Vite frontend skeleton with strict TypeScript configuration.
- Added domain-oriented backend package directories for `auth`, `events`, `seats`, `reservations`, `admin`, and `shared`.
- Added Docker Compose definitions for PostgreSQL 16 and Redis 7 with health checks and named volumes.
- Added `.env.example`, `.gitignore`, and `AGENTS.md` with architecture, security, testing, and development conventions.
- Added environment-based backend configuration for database, Redis, server port, and JWT secret placeholders. No credentials are committed.
- Added empty `database/seed` and `load-tests` directories for later phases.

### Verification results

- Installed locally: Java 21.0.6 LTS, Maven 3.9.9, Node.js 24.8.0, npm 11.6.0, and Git 2.50.1.
- `docker` and `docker compose` are not installed or available on `PATH`; PostgreSQL and Redis containers could not be started.
- `docker-compose.yml` passed a local YAML parse check.
- `frontend/package.json` passed JSON parsing.
- Maven project verification was attempted with an isolated local Maven cache. It could not resolve Spring Boot dependencies because outbound access to Maven Central is unavailable in this environment.
- Frontend dependency installation/build was attempted. It could not complete because outbound npm registry access is unavailable; `frontend/node_modules` was not created.
- Backend and frontend runtime startup, and database service startup, remain pending until Docker and package registry access are available.

### Manual prerequisites

Install Docker Desktop (or another Docker-compatible runtime) and ensure `docker compose version` works. Then run `docker compose up -d` from the repository root. The first Maven and npm verification runs also require access to Maven Central and the npm registry; afterward, the downloaded dependencies can be used offline.

### Next steps

1. Start PostgreSQL and Redis with Docker Compose and confirm health checks.
2. Run `mvn -B -DskipTests package` in `backend/` and launch the Spring Boot application against the local services.
3. Run `npm install`, `npm run lint`, and `npm run build` in `frontend/`, then start Vite.
4. Add Flyway migrations and the first event/seat read models; do not add reservation business logic until the data model and transaction boundaries are reviewed.

## 18. Persistence phase progress

### Completed

- Added Spring Data JPA entities and repositories for users, venues, seats, events, event-specific seat inventory, reservations, reservation items, and idempotency records.
- Added Flyway PostgreSQL migrations for the complete initial schema and realistic demo data: two venues, three scheduled events, and 60 event-seat inventory rows.
- Added foreign keys, indexes, unique constraints, status checks, positive-price checks, and event time-order validation.
- Defined `HELD`, `CONFIRMED`, `CANCELLED`, and `EXPIRED` reservation states. A held reservation requires an expiration timestamp; confirming, cancelling, or expiring clears the hold deadline.
- Added a pessimistic-write repository query that locks requested event-seat rows in UUID order. This is the persistence-level seam for the future transactional reservation service.
- Added PostgreSQL Testcontainers integration tests covering migration seed data, deterministic seat locking, reservation lifecycle persistence, and user-scoped idempotency lookup.

### Important schema decisions

- The schema uses `event_seats` as the current inventory ledger: one row per event/venue seat combination, unique on `(event_id, seat_id)`. Its row is the lock target for future hold/confirm/cancel transactions.
- `event_seats.current_reservation_id` identifies the current owner while `reservation_items` preserves the historical relationship. Cancelling or expiring a reservation can release the inventory row without deleting the reservation history.
- The database prevents conflicting inventory rows structurally with the unique event-seat constraint. The future service must still lock all requested rows in deterministic order and update the reservation plus inventory rows in one transaction.
- Historical reservation items are not globally unique by seat because a cancelled or expired seat may be reserved again later. Current ownership is enforced by the single mutable `event_seats` row.
- Idempotency keys are unique per user, not globally. The request hash is stored so a future service can reject reuse of a key with a different request body; response replay data is retained with an expiration timestamp.
- `app_users` is used instead of `users` to avoid ambiguity with database/user terminology. All identifiers are UUIDs and all timestamps are UTC `TIMESTAMPTZ` values.

### Verification status

- The test suite was invoked with Maven, but this environment could not resolve `spring-boot-starter-parent:3.5.6` because Maven Central DNS/network access is unavailable to the agent. Testcontainers therefore could not be executed here.
- Run `mvn test` from `backend/` in the developer terminal once dependency downloads are available and Docker Desktop is running. The Testcontainers test will start its own PostgreSQL container and apply the real Flyway migrations.

### Next steps

1. Run and fix the Testcontainers suite in the local developer environment.
2. Add the transactional reservation application service using the locked `EventSeatRepository` query and an injectable clock.
3. Add concurrency tests for competing holds, overlapping multi-seat requests, and confirm-versus-expiration races.
4. Add API DTOs/controllers only after the persistence and transaction behavior is reviewed.

## 19. Core REST API progress

### Completed

- Added Spring Security with BCrypt password hashing, stateless signed bearer tokens, registration, login, and authentication failure handling.
- Added public event list, event detail, and event-seat availability endpoints.
- Added authenticated hold creation, hold lookup, confirmation, cancellation, reservation lookup, and user reservation history endpoints.
- Added DTOs for all API responses so JPA entities are never returned directly.
- Added service-layer transaction boundaries. Hold creation locks event-seat rows in deterministic order, releases expired holds during the claim, rejects unavailable seats atomically, and stores idempotency replay data.
- Added centralized structured error responses for validation failures, invalid credentials, missing authentication, missing headers, conflicts, not-found resources, and authorization failures.
- Added OpenAPI metadata and Swagger UI through `springdoc-openapi-starter-webmvc-ui`. The documentation is available at `/swagger-ui.html` when the backend is running.
- Added unit coverage for bearer-token identity/role round trips and PostgreSQL-backed MockMvc integration coverage for registration, login failure, event/seat retrieval, invalid input, missing authentication, and cross-user authorization failure.

### API decisions

- Registration returns `201 Created` with a bearer token so the first client request does not require a second login call.
- Event list and seat availability are public reads. Hold and reservation endpoints require authentication.
- `Idempotency-Key` is required for hold creation and is scoped to the authenticated user. The request hash prevents reusing a key with different event-seat input.
- A hold lasts five minutes in the service layer. Confirmation produces a reference such as `RF-ABC123...`; cancellation releases current inventory while retaining historical reservation and item rows.
- The bearer token is a short-lived, HMAC-signed token implemented with Java's standard cryptography APIs to avoid adding a larger JWT dependency for this phase. The token carries user ID, role, and expiration; a later security review can replace it with a standards-library JWT implementation if needed.

### Verification status

- XML and YAML configuration parsing passed after the API changes.
- The backend Maven test command was invoked, but dependency resolution remains blocked in this agent environment because Maven Central DNS/network access is unavailable. Testcontainers execution therefore remains pending.
- No frontend files were changed during this phase.

### Next steps

1. Run `mvn test` from `backend/` in the developer terminal with Docker Desktop running.
2. Start the backend and verify `/swagger-ui.html`, `/api/v1/auth/register`, and the seeded event endpoints manually.
3. Add request/response OpenAPI examples and API-level concurrency tests for competing hold requests.
4. Add Redis caching/rate limiting and WebSocket availability notifications in the later planned phase.

## 22. Frontend MVP progress

### Completed

- Replaced the placeholder frontend with a responsive React/TypeScript application organized into typed API utilities, authentication state, WebSocket subscription logic, reusable components, and route-level pages.
- Connected to the actual Spring Boot endpoints for event discovery, event details, seat availability, registration, login, holds, confirmation, cancellation, and reservation history. No mock reservation behavior was added.
- Added event discovery cards, an accessible keyboard-operable seat map, selection summary, five-minute hold countdown, confirmation/release flow, expired/conflict states, and reservation history.
- Added STOMP-over-WebSocket availability subscriptions with reconnect behavior. Notifications update visible server state; REST remains authoritative and is refetched after conflicts.
- Added an engineering analytics dashboard that labels its metrics as client-derived from live API responses rather than presenting fabricated backend performance data.
- Added loading, empty, error, retry, authentication-required, expired-hold, conflict, and Redis/WebSocket degradation states.
- Added responsive layout rules for desktop, tablet, and mobile breakpoints, visible focus styles, semantic labels, and accessible seat button names.
- Added Tailwind CSS configuration and pinned Tailwind/Vitest/testing-library dependencies to the frontend project metadata for the next clean dependency install. The current sandbox's installed dependency tree predates those additions, so the visual layer retains a buildable CSS fallback until `npm install` refreshes the tree.
- Added a critical `SeatMap` interaction test covering keyboard/button selection callback behavior.

### Frontend verification

- `npm run lint` passed.
- `npm run build` passed with Vite 7.1.4 and produced the production bundle in `frontend/dist`.
- `npm test` could not start because `vitest` is not present in the current `node_modules`; the test source and dependency declarations are present. Run `npm install` from `frontend/`, then `npm test`.
- No frontend performance metrics are claimed. The analytics page displays only live API-derived counts and architecture signals.

### Next steps

1. Run `npm install` in `frontend/` to install the newly declared Tailwind and Vitest dependencies, then run `npm test`.
2. Start the backend and Docker services, then exercise registration, live seat updates, hold/confirm/cancel, and cross-window contention manually.
3. Add browser-level end-to-end smoke tests after the backend integration suite is passing in the developer environment.

## 23. Testing and benchmarking progress

### Completed

- Added `BENCHMARKS.md` with reproducible environment fields, methodology, commands, result tables, limitations, and a no-invention policy for benchmark numbers.
- Added k6 hot-seat and seat-availability scripts under `load-tests/`. The hot-seat script records successful reservations, expected conflicts, unexpected errors, error rate, and standard k6 latency/RPS metrics. The cache script supports enabled/disabled comparison labels.
- Added Playwright configuration and real-API end-to-end scenarios for event discovery/seat-map visibility and registration-to-hold flow.
- Added a backend unit test for reservation lifecycle transitions and retained the PostgreSQL/Testcontainers, API, cache, expiration, WebSocket, Redis-failure, and concurrency suites from previous phases.
- Added `RESERVEFLOW_CACHE_ENABLED` configuration. Setting it to `false` disables Spring cache interception while PostgreSQL behavior remains unchanged, enabling a cache A/B workload.

### Actual verification in this environment

- `npm run lint`: passed.
- `npm run build`: passed; Vite produced the production bundle.
- `npm test`: not started successfully because `vitest` is not installed in the current `node_modules`.
- `k6`: not installed (`command not found`).
- Playwright: not installed in the current frontend dependency tree; browser E2E tests were not run.
- Backend Maven/Testcontainers execution remains blocked by the previously documented Maven Central network/DNS failure.
- No RPS, latency, cache-hit, reservation, conflict, double-booking, or error-rate benchmark values are claimed.

### Next steps

1. Run `npm install`, then `npm test` and `npx playwright install chromium` / `npm run test:e2e`.
2. Install k6, prepare tokens and a disposable hot-seat inventory row, and populate `BENCHMARKS.md` from captured outputs for 10/100/500/1,000 VUs where hardware permits.
3. Compare cache-enabled and cache-disabled seat-read runs with identical data and hardware before making optimizations.

## 24. Reproducible deployment progress

### Completed

- Added production-oriented multi-stage Dockerfiles for the Spring Boot backend and React/Nginx frontend.
- Expanded Docker Compose from infrastructure-only to the complete application: PostgreSQL, Redis, backend, and frontend, with health checks and health-gated dependencies.
- Added container and production Spring profiles, environment-based database/Redis/JWT configuration, and required Compose variables for credentials/secrets.
- Added Spring Boot Actuator health probes, metrics, and Prometheus exposure, plus ECS-style structured console logging and an `X-Request-Id`/MDC request correlation filter.
- Added CI on pushes and pull requests for Maven tests, frontend lint/unit/build, Compose config validation, and image builds.
- Added security workflows for dependency review, Gitleaks secret scanning, and Trivy filesystem vulnerability scanning.
- Added a containerized Playwright smoke workflow and deployment documentation covering local startup and optional AWS ECS/RDS/ElastiCache/App Runner approaches without provisioning resources.
- Added `README.md` with the minimum local startup path and links to deployment and benchmark documentation.

### Secret handling

- `.env` remains ignored by Git; `.env.example` contains only local placeholders.
- Compose requires `POSTGRES_PASSWORD` and `JWT_SECRET` to be supplied through environment configuration instead of embedding credentials in the Compose file or image.
- Production documentation directs secrets to AWS Secrets Manager/SSM or an equivalent task secret mechanism.

### Verification status

- Docker Compose CLI and configuration validation passed: `docker compose config --quiet` exited successfully.
- Frontend `npm run lint` passed.
- Frontend `npm run build` passed and produced the Vite production bundle.
- `package.json`, Compose YAML, application YAML, and Maven XML parsing passed.
- Full `docker compose up -d --build` could not run in this agent session because Docker Desktop's daemon socket was unavailable (`connect: no such file or directory`).
- Backend Maven tests remain blocked before compilation by Maven Central DNS/network access.
- Frontend unit tests remain pending because Vitest is declared but not installed in the current dependency tree.

### Next steps

1. Start Docker Desktop and run `cp .env.example .env && docker compose up -d --build` from the repository root.
2. Verify `docker compose ps`, frontend health, backend readiness, `/actuator/metrics`, Swagger UI, and the end-to-end reservation flow.
3. Run `npm install` in `frontend/` to refresh the newly declared testing/deployment dependencies, then run frontend unit and Playwright tests.
4. Run `mvn test` with Maven Central access and Docker available, then keep actual CI/test results with the project handoff.

## 20. Concurrency-safe reservation engine progress

### Completed

- Changed hold creation to claim the idempotency row before touching inventory using PostgreSQL `INSERT ... ON CONFLICT DO NOTHING`, followed by `SELECT ... FOR UPDATE`. Concurrent identical requests therefore wait for the first transaction and replay its completed response instead of creating another reservation.
- Added pessimistic-write locking for reservation rows and made confirm/cancel acquire inventory locks before the reservation lock. This keeps state-changing operations in a consistent inventory-first lock order and avoids application-instance-local synchronization.
- Kept multi-seat locking deterministic by sorting event-seat UUIDs before the `FOR UPDATE` query.
- Added atomic all-or-nothing seat allocation inside one transaction. Any unavailable seat, invalid inventory state, or failure while building the response rolls back the reservation, inventory changes, and idempotency claim together.
- Added explicit lifecycle guards: `HELD -> CONFIRMED`, `HELD -> CANCELLED`, `HELD -> EXPIRED`, and `CONFIRMED -> CANCELLED`. Cancelled and expired reservations are terminal; confirmation of either is rejected.
- Added an idempotent replay result: a new hold returns `201 Created`, while a successful duplicate request with the same user/key/request hash returns `200 OK` and the original reservation body.
- Added concurrency integration tests for competing users, concurrent duplicate requests, simultaneous cancellation, and confirmation after cancellation. Tests use multiple threads against PostgreSQL Testcontainers and exercise the real service transactions.

### Concurrency strategy and alternatives

PostgreSQL is the correctness boundary because all backend instances share the same database. The unique `(event_id, seat_id)` inventory row identifies the single lockable resource. `SELECT ... FOR UPDATE` serializes competing claims, and the transaction only commits after every requested seat is validated and assigned. Redis locks were not selected because they would add lease/failure semantics without replacing PostgreSQL constraints. Optimistic `@Version` retries were also not selected as the primary strategy: they can work, but pessimistic locking gives clearer behavior for a small hot inventory and avoids allocating several seats before discovering a version conflict. Advisory locks remain an option for coarse-grained event throttling, but row locks are more local and easier to reason about.

### Verification status

- Maven test execution was attempted after the concurrency implementation. It could not resolve `spring-boot-starter-parent:3.5.6` because Maven Central DNS/network access is unavailable to this agent, so no test results or performance claims are being reported.
- XML/YAML parsing checks passed. The actual JUnit/Testcontainers results are pending execution in the developer terminal with network access and Docker Desktop available.

### Next steps

1. Run `mvn test` from `backend/` and keep the actual pass/fail output.
2. If a test exposes a PostgreSQL lock-order or transaction issue, fix it before adding API-level load tests.
3. Add an injectable clock and expiration cleanup service in the next reservation phase.

## 21. Caching, expiration, and real-time updates

### Completed

- Added Redis caching for event pages, event details, and seat availability. Seat availability uses a short five-second TTL; other read caches use a 30-second default TTL.
- Added post-commit cache invalidation and WebSocket publication for successful holds, confirmations, cancellations, and background expirations. Database commits are never rolled back because Redis or WebSocket delivery fails.
- Added configurable hold duration, expiration worker delay, expiration batch size, and hold-request rate limits through environment-backed properties.
- Added a scheduled expiration worker. It selects candidate expired holds without claiming a reservation lock, locks inventory rows in deterministic order, then locks and rechecks the reservation row. Multiple backend instances can therefore process the same candidate safely; only the transaction that still observes an expired `HELD` reservation releases it.
- Added confirm-versus-expiration race handling using the same inventory-first lock order. Confirmation either commits before expiration and wins, or observes the expired state and returns a conflict after committing the release.
- Added Redis-backed per-user/IP hold-request rate limiting with a one-minute window and configurable limit. It returns `429` when Redis is healthy and the limit is exceeded.
- Added fail-open handling for Redis cache and rate-limiter failures. PostgreSQL remains authoritative, so Redis unavailability may remove optimization/protection but cannot permit conflicting seat ownership.
- Added STOMP WebSocket endpoint `/ws` and availability topics at `/topic/events/{eventId}/availability`. Messages contain event ID, changed event-seat IDs, public states, and occurrence time.
- Added tests for cache invalidation, expiration processing, WebSocket publication, and rate-limit behavior when Redis is unavailable.

### Failure-handling strategy

Reservation writes commit only to PostgreSQL. Cache eviction and WebSocket delivery happen in an `afterCommit` callback and are independently guarded; a delivery failure is logged and recovered by the short cache TTL or by the client refetching authoritative REST state. Redis read/write failures are handled by the cache error handler so reads fall through to PostgreSQL. Rate limiting fails open because blocking all reservations when the protective service is down would create an availability failure, while PostgreSQL locking still protects correctness.

### Verification status

- XML and YAML parsing checks passed after this phase.
- Maven test execution was attempted, but this agent cannot resolve Maven Central DNS, so compilation and JUnit/Testcontainers execution could not start. No pass counts or performance metrics are claimed.
- Run `mvn test` from `backend/` with Docker Desktop and Maven Central access to execute the complete persistence, API, concurrency, cache, expiration, WebSocket, and Redis-failure test suites.
