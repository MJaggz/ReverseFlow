# ReserveFlow deployment notes

## Local reproducible startup

Docker Desktop is the recommended local runtime. From the repository root:

```bash
cp .env.example .env
# Change POSTGRES_PASSWORD and JWT_SECRET for any shared environment.
docker compose up -d --build
docker compose ps
```

The frontend is served at `http://localhost:5173`, the backend at `http://localhost:8080`, Swagger UI at `http://localhost:8080/swagger-ui.html`, and health/readiness at `http://localhost:8080/actuator/health/readiness`.

Stop the stack with `docker compose down`. Do not use `docker compose down -v` unless local PostgreSQL and Redis data should be destroyed.

## Environment separation

- Local Compose uses the `container` Spring profile and values from the ignored `.env` file.
- Production-like backend deployments should use the `prod` profile and inject `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `REDIS_HOST`, and `JWT_SECRET` through a secrets manager or task-level secret mechanism.
- Do not put real credentials in Compose files, Dockerfiles, GitHub Actions YAML, `.env.example`, or source code.
- Frontend `VITE_*` values are build-time public configuration. Never put private credentials in them.

## Optional AWS approaches

No AWS resources are provisioned by this project. Any cloud deployment requires explicit approval and an AWS account with budget alerts.

### Small production-inspired deployment

- Push the backend and frontend images to Amazon ECR.
- Run the backend and frontend as separate ECS Fargate services behind an Application Load Balancer.
- Use Amazon RDS for PostgreSQL and ElastiCache for Redis.
- Store database credentials and JWT signing secrets in AWS Secrets Manager or SSM Parameter Store.
- Use CloudWatch logs/metrics and an HTTPS certificate through ACM.

This is operationally realistic but incurs ongoing charges for compute, load balancing, database storage/compute, Redis, logs, and data transfer. Exact costs depend heavily on region, instance class, storage, uptime, traffic, backups, and free-tier eligibility. Check the current AWS pricing calculators before spending money; this repository does not claim a current price.

### Lower-operations alternatives

- AWS App Runner can simplify container hosting for the frontend/backend, but the database and Redis still need managed services and networking.
- A single EC2 instance running Compose is cheaper to understand but creates a single point of failure and leaves patching, backups, scaling, and secret handling to the operator. It is suitable only for a temporary demo, not a production recommendation.

## Production readiness gaps

Before a public deployment, add HTTPS-only ingress, refresh-token/session policy, backups and restore drills, database migration rollback planning, alerting, log retention, rate-limit tuning, CORS restrictions, and a tested horizontal scaling/WebSocket fan-out strategy. These remain outside the solo-developer MVP unless explicitly approved.
