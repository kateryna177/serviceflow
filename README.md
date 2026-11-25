# ServiceFlow

E-service system for resource allocation and scheduling of technical maintenance services.
Bachelor thesis, Vilnius University Šiauliai Academy (Software Engineering).
The full description is in the thesis; architecture decisions and diagrams are in `docs/`.

## What the system does

- **Customers** create service requests (type, address, preferred time window, urgency) and follow their status and notifications.
- **Dispatchers** see all requests, assign visits by hand (every assignment is checked against skills, working hours, absences, travel time and overlaps) or run **automatic planning**: a deterministic constructive heuristic that orders requests by priority and SLA and picks the cheapest feasible slot (waiting, driving, preferred window, SLA). The result can be previewed before it is applied, and every visit carries an explanation.
- **Re-planning**: when a technician is absent, the automatic visits that fall into the absence are released and planned again; manually locked visits are reported as needing attention.
- **Technicians** see "My day", start and complete work orders and write off spare parts.
- **Notifications** (in-app) tell customers and technicians when a visit is scheduled, moved or cancelled.
- **KPI page** for dispatchers and administrators: SLA share, overdue requests, utilization, average wait.

## Requirements

- Docker Desktop (includes Docker Compose) and Git. Nothing else is needed to run the system.
- For development without Docker for the app: JDK 21, Maven 3.9+, Node 22+.

## Download and run

```bash
git clone https://github.com/kateryna177/serviceflow.git
cd serviceflow
docker compose up --build
```

The first start downloads images and builds the project, which takes a few minutes.
When it is ready:

- Web application: http://localhost:8081
- API health check: http://localhost:8080/actuator/health

Stop with `Ctrl+C`; remove the containers and the database with `docker compose down -v`.

## Sign in

With `DEMO_DATA=true` (the default in `docker-compose.yml`, **development only**) four accounts
are created on an empty database. All use the password `Password123!`.

| Role | Email |
|---|---|
| Administrator | admin@serviceflow.test |
| Dispatcher | dispatcher@serviceflow.test |
| Technician | technician@serviceflow.test |
| Customer | customer@serviceflow.test |

## A short tour (about 10 minutes)

1. Sign in as the **administrator**. Open *Technicians* and give the technician profile skills
   (for example HVAC_BASIC, REFRIGERANT) and working hours (Monday to Friday, 08:00 to 17:00)
   and a home location. Reference data (service types, skills) is created by the migrations.
2. Sign in as the **customer** and create two or three service requests (use different urgency levels).
3. Sign in as the **dispatcher**. Open the requests and run **automatic planning**: look at the
   preview, then apply it. Open the schedule board and read the explanation of a visit.
4. Add an **absence** for the technician on a day that has a visit and see which visits were planned again.
5. Open the **KPI** page, then sign in as the customer again and read the **Notifications**.
6. Sign in as the **technician**, open *My day*, start a visit and complete it with a spare part.

## Develop without Docker for the app

```bash
docker compose up db                              # only PostgreSQL
cd backend  && DEMO_DATA=true mvn spring-boot:run # API on :8080, Flyway applies the migrations
cd frontend && npm install && npm run dev         # UI on :5173, /api is proxied to :8080
```

## Tests

```bash
cd backend  && mvn verify      # 190 unit and service tests
cd frontend && npm run build   # type-check + production build
```

The same checks run in GitHub Actions on every push (`.github/workflows/ci.yml`).
Database constraint checks (no overlapping visits, one active visit per request, notifications,
planning, work orders) are SQL scripts in `docs/verification/`; run them with `psql` against a
database that has the migrations applied.

## Structure

```
backend/    Spring Boot 4 (Java 21), PostgreSQL 16, Flyway migrations V1-V5
            scheduling.core  pure scheduling code: feasibility checker, travel model, heuristic
frontend/   React + TypeScript + Vite
docs/       adr/ architecture decision records, diagrams/ PlantUML, verification/ SQL checks
```

## Notes

- The demo accounts and the default JWT secret are for development only. For any real use set
  `DEMO_DATA=false` and your own `JWT_SECRET` (see `.env.example`).
- Travel times are estimated from straight-line distance (factor 1.3, 40 km/h); real traffic is not used.
