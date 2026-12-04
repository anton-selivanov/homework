# Homework

**Homework** — a little site for easy homework: not a publishing site, but a
shared classroom. A few
editors (core administrators) build the content; the whole community reads and practices
it with one low-friction login. The point is the learning loop, run together:

```
teach → structure → schedule → practice → check → repeat
```

## What it does

- **Posts** — markdown + media content in a subject hierarchy, with parent/kid visibility
- **Calendar** — a weekly schedule of study occasions
- **Errands** — scheduled practice: SIMPLE tasks, HABIT streaks, auto-graded QUIZs
- **Quiz pools** — durable, reusable question banks
- **Books** — interlinked page collections (the in-app User / Admin / Developer guides ship as seeders, with screenshots)
- **Accounts & roles** — ADMIN ⊃ EDITOR ⊃ READER, JWT auth, append-only audit trail
- **Seeders** — self-contained JSON content packages: create / run / drop / export / import from the admin UI

## Tech stack

| Layer | Tech |
| --- | --- |
| Backend | Spring Boot 3.5 · Java 25 · PostgreSQL 16 · Spring Security + JWT |
| Frontend | React 19 · TypeScript · Vite · React Router · CSS Modules |
| Deployment | Docker Compose (db + backend + nginx-served SPA) |

## Quick start (development)

```bash
./start.sh    # backend on :3001, frontend on :5173 (dev seeding on)
./stop.sh
```

Manual:

```bash
cd backend  && mvn spring-boot:run   # :3001
cd frontend && npm run dev           # :5173
```

The first dev boot seeds the `example` package (a demo environment: `parent1` /
`changeme` as EDITOR, `kid1` / `changeme` as READER, …) so there is something to
log in as.

## Production deployment

Docker Compose is the supported production method:

```bash
cp .env.example .env    # set DB_PASSWORD and JWT_SECRET
./deploy.sh             # or: docker compose build --pull && docker compose up -d
```

See [`DEPLOYMENT.md`](DEPLOYMENT.md) for the full guide: architecture, security
model, environment configuration, and troubleshooting.

## Documentation

| Doc | What it owns |
| --- | --- |
| [`AGENTS.md`](AGENTS.md) | Project goals, roles & permissions, configuration, the documentation map |
| [`docs/DATA_MODEL.md`](docs/DATA_MODEL.md) | The 5-table + product-kinds data model (the spec / ADR) |
| [`backend/ARCHITECTURE.md`](backend/ARCHITECTURE.md) | Backend internals: data model, services, API conventions, auth |
| [`frontend/ARCHITECTURE.md`](frontend/ARCHITECTURE.md) | Frontend layout, routes, hooks, conventions |
| [`DEPLOYMENT.md`](DEPLOYMENT.md) | Docker Compose, the nginx proxy, deploy & troubleshooting |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | How to develop, code conventions, tests, pull requests |

## License

[MIT](LICENSE) — free to use, modify and redistribute; see the license file for terms.
