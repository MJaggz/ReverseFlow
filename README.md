# ReserveFlow

ReserveFlow is a production-inspired resource reservation platform built as a Spring Boot modular monolith with a React frontend, PostgreSQL, Redis, and WebSockets.

## Start the complete application

Prerequisites: Docker Desktop. Then:

```bash
cp .env.example .env
docker compose up -d --build
docker compose ps
```

Open `http://localhost:5173`. The backend health endpoint is `http://localhost:8080/actuator/health/readiness`; API documentation is at `http://localhost:8080/swagger-ui.html`.

To stop the stack while preserving named volumes:

```bash
docker compose down
```

## Development commands

```bash
# Backend
cd backend
mvn test
mvn spring-boot:run

# Frontend
cd frontend
npm install
npm run lint
npm test
npm run build
```

The backend uses PostgreSQL as the reservation correctness boundary. Redis is an optimization/rate-limit dependency; cache failures fail open and cannot permit double-booking. All runtime credentials are environment variables; `.env` is ignored by Git.

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for AWS options and cost considerations, and [BENCHMARKS.md](BENCHMARKS.md) for reproducible load-testing commands and result recording.
