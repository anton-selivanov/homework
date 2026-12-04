# Contributing

Thanks for helping improve Homework. A few ground rules keep the project
consistent — the authoritative docs live alongside this file and take
precedence where they disagree.

## Before you start

- Read `README.md` (what the project is, quick start) and `AGENTS.md`
  (roles, permissions, configuration, the documentation map).
- Architecture details: `backend/ARCHITECTURE.md`, `frontend/ARCHITECTURE.md`.
- The data model is specified in `docs/DATA_MODEL.md` — treat it as the ADR.

## Local development

```bash
./start.sh     # backend on :3001 (Java 25 + Maven), frontend on :5173 (Vite)
./stop.sh
```

- Backend needs PostgreSQL at `localhost:5432/appdb` (see `schema.sql`).
- Frontend talks to the backend through the relative `/api` base
  (Vite dev proxy — no hardcoded URLs).

## Code conventions

- **Backend** — Spring Boot, Java 25. Controllers stay thin; business logic
  lives in `service/`. DTOs are records; no Lombok.
- **Frontend** — React 19 + TypeScript (strict) + CSS Modules.
  - Types are imported from the `../types` barrel, never per-domain files.
  - All HTTP goes through `src/api/<domain>.ts` — no inline `fetch`.
  - API datetimes use `utils/timezone.ts` helpers — never `Date.toISOString()`.
- **Formatting** — Prettier (frontend), `.editorconfig` repo-wide. Run
  `npm run lint` in `frontend/` before committing.
- **Case-sensitive imports** — the production build runs on Linux; a
  `./Foo.module.css` import must match the file's exact case (macOS hides
  mismatches).

## Tests

```bash
cd backend  && mvn test          # unit suite (integration tests are opt-in)
cd frontend && npm test          # vitest
cd frontend && npm run build     # typecheck + production bundle
```

## Pull requests

Small, focused PRs are easier to review. For each one:

1. Explain the problem and the approach in the description.
2. `mvn test` and `npm run lint && npm test && npm run build` both pass.
3. If you changed an API contract or the data model, update the matching
   doc (`backend/ARCHITECTURE.md` / `docs/DATA_MODEL.md`) in the same PR.
4. No secrets, no personal data — see `.gitignore` for what never gets
   committed (`.env`, private seeders, backups, local tooling).

## Reporting issues

Include the app version, the OS/deployment target (macOS dev vs Ubuntu
Docker), and — for API bugs — the request/response from Swagger UI
(`/swagger-ui/index.html`) or the browser network log.
