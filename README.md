# CodeCraft Studio — Backend

Spring Boot API for CodeCraft Studio, the local video-production tool behind **Algo Craft by Aniket**.
See [PLAN.md](PLAN.md) for the full roadmap.

## Status: Milestone 1 (Foundation) — backend

| Area      | Endpoints                                                                                                    |
|-----------|--------------------------------------------------------------------------------------------------------------|
| Channels  | `POST/GET /api/v1/channels`, `GET/PUT /api/v1/channels/{id}`                                                 |
| Projects  | `POST/GET /api/v1/projects` (filters: `status`, `channelId`, paging), `GET/PUT/DELETE /api/v1/projects/{id}` |
| Dashboard | `GET /api/v1/dashboard` — counts by lifecycle bucket + 5 most recent projects                                |
| Ops       | `GET /actuator/health`, Swagger UI at `/swagger-ui.html`                                                     |

The channel *Algo Craft by Aniket* is seeded by migration `V2`.

## Prerequisites

- JDK 21+ (Maven comes via the wrapper)
- Docker Desktop (for PostgreSQL and integration tests)

## Run locally

```powershell
copy .env.example .env          # fill in values
docker compose up -d            # PostgreSQL on localhost:5432
.\mvnw.cmd spring-boot:run      # API on http://localhost:8080
```

Database defaults (`codecraft` / `codecraft` / `codecraft`) match `docker-compose.yml`; override with
`DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`. Media workspace defaults to `~/codecraft-workspace`
(override with `WORKSPACE_PATH`).

## Test

```powershell
.\mvnw.cmd test
```

Testcontainers integration tests are skipped automatically when Docker is not available.

## Example

```powershell
curl -X POST http://localhost:8080/api/v1/projects -H "Content-Type: application/json" `
  -d '{"channelId":"3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11","title":"How Java HashMap Works Internally"}'
```
