# Homework - Deployment Guide

Full-stack educational web application using Spring Boot and React/TypeScript.
Manages study materials, posts, subjects, calendar events, and user authentication.

**Target Environment:** Ubuntu VM with Docker daemon.

Scale: ~3 family members plus under 1000 classmates as read-only guests.

**Access Model:** Public login page for non-authenticated users; authenticated read/write
access for authorized users only.

---

## Table of Contents

1. [Architecture Overview](#architecture-overview)
2. [Quick Deploy (Recommended)](#quick-deploy-recommended)
3. [Infrastructure Files](#infrastructure-files)
4. [Security Model](#security-model)
5. [Environment Configuration](#environment-configuration)
6. [Production Hardening](#production-hardening)
7. [Health Checks & Monitoring](#health-checks--monitoring)
8. [Backup & Recovery](#backup--recovery)
9. [Rolling Updates](#rolling-updates)
10. [Troubleshooting](#troubleshooting)

---

## Architecture Overview

```text
                +----------------+
                |   Ubuntu VM    |
                |   (host OS)    |
                |                |
        +-------v--------------v-------+
        |    Docker Engine / Desktop     |
        |                                |
        |  +----------------+            |
        |  |  frontend:     |  :80       |
        |  |  nginx:alpine  |+---------->+ Public Internet
        |  +-------+--------+            |
        |        | proxy /api/*          |
        |  +-----v--------+              |
        |  | backend:     |  :8080       |
        |  | springboot   |<-------------+ (authenticated)
        |  +-------+--------+            |
        |        |                       |
        |  +-----v--------+              |
        |  | db:          |  :5432       |
        |  | postgres:16  | (internal)   |
        |  +--------------+              |
        +--------------------------------+
                |
        +-------v--------+
        |  macOS Host    |
        |  (Docker CLI)  |
        +----------------+
```

| Component | Technology | Port (Dev) | Port (Prod) | Auth Required |
| --- | --- | --- | --- | --- |
| Frontend | React 19 + Vite to Nginx | 5173 | 80 | No |
| Backend API | Spring Boot 3.5 | 3001 to 8081 | 8080 (internal) | Yes |
| Database | PostgreSQL 16 | 5432 | 5432 (internal) | None |

---

## Quick Deploy (Recommended)

This is the **only supported production deployment method** for this installation.

### Prerequisites on Ubuntu VM

```bash
# Install Docker Engine
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker $USER
newgrp docker

# Verify
docker --version
docker compose version
```

### One-Click Deploy

```bash
# From project root on the Ubuntu VM
chmod +x deploy.sh
./deploy.sh
```

That's it. The script will:

1. Validate Docker and dependencies
2. Generate `.env` with secure credentials (if missing)
3. Build Docker images
4. Start all services
5. Wait for health checks to pass

### Environment isolation (test vs production)

If you ship the source to a separate host (via your own remote-deploy tooling —
local-only scripts, not part of this public repo), it should carry **source code
only**. Environment-specific content is deliberately excluded so nothing test-only
ever reaches production:

- **`.env`** (DB password, JWT secret, host/port settings) is **excluded** from the
  transfer and generated fresh *on the target host*. Never copy a test `.env` to
  production.
- **DB contents** live in the `pgdata` Docker named volume and **user uploads** in the
  `uploads` volume. Neither is in the source tree, so neither is ever transferred.
- Build artifacts (`node_modules`, `target`, `dist`), `backend/uploads/**`,
  `backups/**`, and local-only helper scripts are also excluded.

### Manual Deploy

```bash
# Copy environment template
cp .env.example .env

# Edit .env - set strong DB_PASSWORD and JWT_SECRET
nano .env

# Build and start
docker compose build --pull
docker compose up -d

# Verify
docker compose ps
curl http://localhost/api/post
```

---

## Infrastructure Files

| File | Purpose |
| --- | --- |
| `docker-compose.yml` | Service orchestration (db, backend, frontend) |
| `backend/Dockerfile` | Multi-stage Spring Boot build to JRE runtime |
| `frontend/Dockerfile` | Multi-stage React build to Nginx serve |
| `frontend/nginx.conf` | SPA routing + API proxy to backend |
| `.env.example` | Template for environment variables |
| `deploy.sh` | Automated one-click deployment script |

### Architecture Components

**docker-compose.yml** - Orchestrates 3 services:

- **db**: PostgreSQL 16 with schema init from `schema.sql`
- **backend**: Spring Boot on internal port 8080 (exposed as 8081)
- **frontend**: Nginx serving React SPA, proxying `/api/*` and `/uploads/*` to backend

**Network topology:**

- Frontend port 80 to public HTTP access
- Backend port 8081 to only accessible via frontend nginx proxy (internal:8080)
- Database port 5432 to internal Docker network only (exposed for VM maintenance)

---

## Security Model

### Access Control Matrix

| User Type | View Home | View Posts | Read Posts | Write Posts | Admin |
| --- | --- | --- | --- | --- | --- |
| Guest (no login) | yes (login page) | no | no | no | no |
| READER | yes | yes | yes | no | no |
| EDITOR | yes | yes | yes | yes | no |
| ADMIN | yes | yes | yes | yes | yes |

### Authentication Flow

1. **Unauthenticated users** see the login page only (redirected by React Router).
2. **Authenticated READER** — can browse posts, subjects, calendar (read-only).
3. **Authenticated EDITOR** — can create/edit posts, events, manage media.
4. **ADMIN** — full access, including the `POST /api/auth/admin/reset-password` endpoint.

### JWT-Based Authentication

- Token stored in `localStorage` as `token`
- Sent via `Authorization: Bearer <token>` header
- Admin endpoints protected by `hasRole("ADMIN")`
- POST/PUT/DELETE require `ADMIN` or `EDITOR` role

### Production Security Checklist

- [ ] Generate strong DB_PASSWORD: `openssl rand -hex 16`
- [ ] Generate JWT_SECRET: `openssl rand -hex 32`
- [ ] CORS restricted to production domain (`app.cors.allowed-origins`)
- [ ] HTTPS/TLS via reverse proxy (Caddy/Nginx on host)
- [ ] No default passwords committed
- [ ] `.env` excluded from version control (in `.gitignore`)

## Environment Configuration

### Production application.properties Override

```properties
# -- Database (use environment variables) ------------
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/appdb}
spring.datasource.username=${DB_USER:studyuser}
spring.datasource.password=${DB_PASSWORD:}

# -- Security ----------------------------------------
# JWT secret (generate strong random string)
app.jwt.secret=${JWT_SECRET:your-minimum-256-bit-secret-key-here}

# -- Server ------------------------------------------
server.port=${SERVER_PORT:8080}
server.forward-headers-strategy=framework

# -- CORS (restrict to production domain) ------------
app.cors.allowed-origins=${ALLOWED_ORIGINS:https://yourdomain.com}

# -- File Upload -------------------------------------
spring.servlet.multipart.max-file-size=5GB
spring.servlet.multipart.max-request-size=5GB

# -- JPA ---------------------------------------------
spring.jpa.hibernate.ddl-auto=none
spring.jpa.properties.hibernate.jdbc.time_zone=UTC

# -- Logging -----------------------------------------
logging.level.com.homework=INFO
logging.level.org.springframework.security=WARN
logging.file.name=/var/log/homework/backend.log
logging.file.max-size=100MB
logging.file.max-history=30
```

### Production .env (Root)

```bash
# -- Database ----------------------------------------
DB_HOST=localhost
DB_PORT=5432
DB_USER=studyuser
DB_PASSWORD=<strong-random-password>
DB_NAME=appdb

# -- JWT ---------------------------------------------
JWT_SECRET=<generate-with: openssl rand -hex 32>
JWT_EXPIRATION=86400000

# -- Server ------------------------------------------
SERVER_PORT=8080

# -- Frontend API URL --------------------------------
VITE_API_URL=https://api.your-domain.com
```

> **IMPORTANT:** Never commit `.env` files. Add to `.gitignore`:
>
> ```text
> .env
> .env.local
> .env.*.local
> ```

---

## Database Setup

### Schema Initialization

The application uses `schema.sql` via `spring.sql.init.mode=always`. In production:

```bash
# Connect to PostgreSQL
psql -U studyuser -d appdb -h localhost

# Verify tables
\dt

# Seed data is created programmatically by the seeder packages (D25 — seeding is
# OFF by default; the DataInitializer boot runner runs only when app.seed.enabled=true)
```

### Migration Strategy (Future)

For production environments requiring schema migrations, consider Flyway:

```xml
<!-- Add to pom.xml -->
<dependency>
    <groupId>org.flywaydb</groupId>
    <artifactId>flyway-core</artifactId>
</dependency>
<dependency>
    <groupId>org.flywaydb</groupId>
    <artifactId>flyway-database-postgresql</artifactId>
</dependency>
```

Then create `backend/src/main/resources/db/migration/`:

```text
V1__initial_schema.sql
V2__add_new_field.sql
V3__update_posts_table.sql
```

---

## Production Hardening

### Security Checklist

- [ ] Change default database passwords
- [ ] Generate strong JWT secret (min 256 bits)
- [ ] Configure CORS for production domains only
- [ ] Enable HTTPS/TLS everywhere
- [ ] Set `spring.jpa.properties.hibernate.jdbc.time_zone=UTC`
- [ ] Restrict admin endpoints to ADMIN role
- [ ] Enable rate limiting (add Spring Boot RateLimiter or use Nginx `limit_req`)
- [ ] Remove `spring-boot-devtools` from production builds
- [ ] Disable debug endpoints in production
- [ ] Configure security headers via Nginx:

```nginx
add_header X-Frame-Options "SAMEORIGIN" always;
add_header X-Content-Type-Options "nosniff" always;
add_header X-XSS-Protection "1; mode=block" always;
add_header Referrer-Policy "strict-origin-when-cross-origin" always;
```

### JVM Hardening

```bash
java \
  -XX:+UseG1GC \
  -XX:MaxGCPauseMillis=200 \
  -XX:+HeapDumpOnOutOfMemoryError \
  -XX:HeapDumpPath=/var/log/homework/ \
  -Djava.security.egd=file:/dev/./urandom \
  -jar backend-1.0.0.jar
```

---

## Health Checks & Monitoring

### Backend Health Endpoint

Add Spring Boot Actuator:

```xml
<!-- Add to pom.xml -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

```properties
# application.properties
management.endpoints.web.exposure.include=health,info,liveness,readiness
management.endpoint.health.show-details=always
management.endpoint.health.probes.enabled=true
```

### Nginx Health Check

```nginx
location /health {
    proxy_pass http://backend:8080/actuator/health;
}

location /ready {
    proxy_pass http://backend:8080/actuator/health/readiness;
}
```

### Monitoring with systemd

```bash
# Service status
sudo systemctl status homework-backend

# Resource usage
sudo systemctl show homework-backend --property=MemoryUsage,CPUUsageNSec
```

---

## Backup & Recovery

### Database Backup

```bash
#!/bin/bash
# backup.sh
BACKUP_DIR="/var/backups/homework"
DATE=$(date +%Y%m%d_%H%M%S)
mkdir -p "$BACKUP_DIR"

pg_dump -U studyuser -d appdb -h localhost --format=plain > "$BACKUP_DIR/db_${DATE}.sql"
# For compressed:
# pg_dump -U studyuser -d appdb -h localhost | gzip > "$BACKUP_DIR/db_${DATE}.sql.gz"

# Retain last 30 days
find "$BACKUP_DIR" -name "db_*.sql*" -mtime +30 -delete
```

Cron schedule:

```bash
echo "0 2 * * * /opt/homework/backup.sh" | sudo tee /etc/cron.d/homework-backup
```

### Image Uploads Backup

```bash
rsync -avz /opt/homework/backend/uploads/ backups/homework-images/
```

---

## Rolling Updates

### Docker Compose Update

```bash
# Pull latest images and restart
docker compose pull
docker compose up -d --no-deps backend
# Wait for health check
sleep 30
docker compose up -d --no-deps frontend
```

### Bare Metal Update

```bash
# Backend
cd /opt/homework/backend
git pull
mvn clean package -DskipTests
sudo systemctl restart homework-backend

# Frontend
cd /opt/homework/frontend
git pull
npm ci --omit=dev
npm run build
sudo rsync -av dist/ /var/www/html/
```

---

## Troubleshooting

### Common Issues

| Problem | Solution |
| --- | --- |
| Backend won't start | Check `journalctl -u homework-backend -n 50` |
| CORS errors | Check allowed origins match the frontend domain |
| Database connection failed | Check pg_isready and verify creds |
| Images not loading | Verify uploads directory exists and is readable |
| Frontend 404 on refresh | Nginx try_files must be configured correctly |
| High memory usage | Tune JVM heap with -Xmx512m -Xms256m |
| Frontend build fails on VM but works on your Mac | Case mismatch — macOS is case-insensitive, Linux is not. A `./Foo.module.css` import must match the file's exact case. See "Case-sensitive imports" below. |
| "Deploy Complete!" but the site is unreachable | That banner is not a success signal (it prints even when the remote build fails). See "Verifying a successful deploy" below. |
| Site works on LAN but not over the internet | The VM has a private IP (192.168.x.x). Public access needs a router port-forward or a tunnel. See "Reachability from the internet" below. |

### Case-sensitive imports (build works on macOS, fails on the VM)

The dev machine (macOS) uses a **case-insensitive** filesystem, so `Sidebar.tsx`
importing `./Sidebar.module.css` silently resolves to a file actually named
`sidebar.module.css`. The production build runs on **case-sensitive Linux**
inside Docker, where the same import is a hard error:

```text
Could not resolve "./Sidebar.module.css" from "src/components/nav/Sidebar.tsx"
target frontend: failed to solve: process "/bin/sh -c npm run build" ... exit code: 1
```

Because `deploy.sh` runs with `set -euo pipefail`, that failed build aborts the
deploy **before `docker compose up`**, so no container is ever started. The
symptom is "connection refused" on port 80 — not a backend or DB error.

- **Rule:** CSS-module (and any asset) filenames must match their imports
  exactly, case-for-case. Convention here is PascalCase matching the component
  (`Sidebar.module.css`, `PostCard.module.css`).
- **Detect:** run a case-sensitive import audit before deploying, or trust the
  Linux Docker build as the source of truth.

### Verifying a successful deploy

"Deploy Complete!" is **not** proof the stack is up. After any deploy, confirm
the real state on the VM:

```bash
docker compose ps            # db + backend (healthy), frontend (Up)
curl -i http://localhost/                    # expect 200 (React index.html)
curl -i http://localhost/api/subject         # expect 401 (auth-gated) — NOT a network error
curl -i http://localhost:8081/v3/api-docs    # expect 200 (backend healthy)
```

A `401` from an `/api/...` call means the full nginx → backend → database path
is healthy. A **timeout or "connection refused"** means a container isn't
running or the firewall is blocking.

### Reachability from the internet

The VM's address (e.g. `192.168.1.100`) is a **private LAN IP** (RFC 1918). It is
reachable from devices on that network but **never from the public internet** —
private addresses are not globally routable. For real external access:

- **Router port-forward:** public IP → `<vm-lan-ip>:80` (the ISP must give a
  real public IP, not CGNAT).
- **Tunnel:** Tailscale (simplest, private), or a Cloudflare Tunnel / ngrok on the VM.

### Connection Pool Tuning

If experiencing "too many clients" errors:

```properties
# application.properties
spring.datasource.hikari.maximum-pool-size=10
spring.datasource.hikari.minimum-idle=5
spring.datasource.hikari.idle-timeout=300000
spring.datasource.hikari.connection-timeout=20000
spring.datasource.hikari.max-lifetime=600000
```

### Docker Compose Quick Reference

```bash
# Start all services
docker compose up -d

# View logs
docker compose logs -f backend
docker compose logs -f db

# Restart services
docker compose restart backend
docker compose restart frontend

# Stop all services
docker compose down

# Stop and remove volumes (deletes database)
docker compose down -v

# Update images
docker compose pull
docker compose up -d --no-deps backend
