# ServiceFlow

E-service system for resource allocation and scheduling of technical maintenance services
(bachelor thesis, Vilnius University Šiauliai Academy). Full specification: see the thesis
and `docs/`.

## Run everything (Docker)

```bash
docker compose up --build
```

- Web app: http://localhost:8081
- API health: http://localhost:8080/actuator/health

With `DEMO_DATA=true` (the default in `docker-compose.yml`, **development only**) four accounts are created,
all with the password `Password123!`:

| Role | Email |
|---|---|
| Administrator | admin@serviceflow.test |
| Dispatcher | dispatcher@serviceflow.test |
| Technician | technician@serviceflow.test |
| Customer | customer@serviceflow.test |

## Develop without Docker for the app

```bash
docker compose up db                              # only PostgreSQL
cd backend  && DEMO_DATA=true mvn spring-boot:run # API on :8080, Flyway applies the migrations
cd frontend && npm install && npm run dev         # UI on :5173, /api is proxied to :8080
```

Requirements: JDK 21, Maven 3.9+, Node 22+, Docker.

## Tests

```bash
cd backend  && mvn verify      # unit tests
cd frontend && npm run build   # type-check + production build
```

Database constraint checks (no overlapping appointments, one active appointment per request, etc.):
`docs/verification/db-constraints-check.sql` (run it with `psql` against a database that has the migrations applied).

## Structure

```
backend/    Spring Boot 4 (Java 21), Flyway migrations in src/main/resources/db/migration
frontend/   React + TypeScript + Vite
docs/       adr/ (architecture decisions), diagrams/ (PlantUML), verification/
```
