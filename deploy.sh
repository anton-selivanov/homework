#!/bin/bash
# Homework - One-Click Deploy Script
# Target: Ubuntu VM with Docker daemon on macOS
set -euo pipefail

# Colors
GREEN='\033[0;32m'
BLUE='\033[0;34m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

echo -e "${GREEN}============================================${NC}"
echo -e "${GREEN}  Homework - One-Click Deployer${NC}"
echo -e "${GREEN}============================================${NC}"
echo ""

# ── Pre-flight Checks ──────────────────────────────

# Check Docker
if ! command -v docker &> /dev/null; then
    echo -e "${RED}Error: Docker is not installed.${NC}"
    exit 1
fi

# Check Docker Compose
if ! docker compose version &> /dev/null; then
    echo -e "${RED}Error: Docker Compose plugin not available.${NC}"
    exit 1
fi

# Check if .env exists
if [ ! -f .env ]; then
    echo -e "${YELLOW}WARNING: .env file not found. Copying from .env.example...${NC}"
    cp .env.example .env
    
    # Generate secure password if placeholder
    if grep -q "<generate with:" .env 2>/dev/null; then
        sed -i "s|DB_PASSWORD=<generate with: openssl rand -hex 16>|DB_PASSWORD=\$(openssl rand -hex 16)|" .env
    fi
    
    # Generate JWT secret if placeholder
    if grep -q "<your-256-bit-secret>" .env 2>/dev/null; then
        sed -i "s|JWT_SECRET=<your-256-bit-secret>|JWT_SECRET=\$(openssl rand -hex 32)|" .env
    fi
    
    echo -e "${GREEN}  .env created. Please review and update values if needed.${NC}"
fi

# Check Docker is running
if ! docker info &> /dev/null; then
    echo -e "${RED}Error: Docker daemon is not running.${NC}"
    exit 1
fi

echo -e "${GREEN}  Docker: OK${NC}"
echo -e "${GREEN}  Docker Compose: OK${NC}"
echo ""

# ── Pre-deploy DB Backup ─────────────────────────────
echo -e "${BLUE}Creating pre-deploy DB backup (if DB is running)...${NC}"
mkdir -p backups
TIMESTAMP=$(date +%Y%m%d_%H%M%S)
if docker compose ps db 2>/dev/null | grep -q "Up"; then
    docker compose exec -T db \
        pg_dump -U "${DB_USER:-studyuser}" appdb \
        > "backups/pre_deploy_${TIMESTAMP}.sql" 2>/dev/null \
    && echo -e "${GREEN}  Backup saved: backups/pre_deploy_${TIMESTAMP}.sql${NC}" \
    || echo -e "${YELLOW}  Backup failed - check DB credentials${NC}"
else
    echo -e "${YELLOW}  Skipped (DB not running - first deploy?)${NC}"
fi
echo ""
# ── Pre-build Cleanup ──────────────────────────────
echo -e "${BLUE}Cleaning up old containers and images...${NC}"
docker compose down --remove-orphans 2>/dev/null || true
echo ""

# ── Build & Deploy ─────────────────────────────────
echo -e "${BLUE}Building images (this may take a few minutes)...${NC}"
docker compose build --pull
echo ""

echo -e "${BLUE}Starting services...${NC}"
docker compose up -d
echo ""

# ── Wait for the backend to be ready (authoritative) ──────────
# Uses /v3/api-docs (the one stable endpoint that returns 200 without a JWT).
# /api/* now requires auth, so probing it with `curl -f` can never pass.
echo -e "${BLUE}Waiting for the backend to become ready...${NC}"
MAX_WAIT=120
WAIT_COUNT=0
BACKEND_READY=no
while [ $WAIT_COUNT -lt $MAX_WAIT ]; do
    code=$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8081/v3/api-docs 2>/dev/null || true)
    code=${code:-000}
    if [ "$code" = "200" ]; then
        BACKEND_READY=yes
        echo -e "${GREEN}Backend is ready! (${WAIT_COUNT}s)${NC}"
        break
    fi
    WAIT_COUNT=$((WAIT_COUNT + 5))
    echo -e "${BLUE}  Waiting... ${WAIT_COUNT}s (backend ${code})${NC}"
    sleep 5
done

if [ "$BACKEND_READY" != "yes" ]; then
    echo -e "${RED}ERROR: backend did not become ready within ${MAX_WAIT}s.${NC}"
    echo -e "${YELLOW}--- recent backend log ---"
    docker compose logs --tail=40 backend 2>&1 | sed 's/^/    /' || true
    echo -e "${YELLOW}--- current status ---"
    docker compose ps
    exit 1
fi

# ── Verify the full stack is actually serving ─────────────────
# A successful build is not the same as a working deploy: confirm the frontend
# serves (200) and the API is up and auth-gated (401). Anything else is a FAIL.
echo -e "${BLUE}Verifying the deployed stack...${NC}"
fe_code=$(curl -s -o /dev/null -w '%{http_code}' http://localhost/ 2>/dev/null || true)
api_code=$(curl -s -o /dev/null -w '%{http_code}' http://localhost/api/subject 2>/dev/null || true)
echo "  frontend  GET /            -> ${fe_code:-none}   (expect 200)"
echo "  api       GET /api/subject -> ${api_code:-none}   (expect 401, auth-gated)"
if [ "${fe_code:-}" != "200" ]; then
    echo -e "${RED}ERROR: frontend not serving (expected 200, got ${fe_code:-none})${NC}"
    docker compose ps
    exit 1
fi
if [ "${api_code:-}" != "401" ] && [ "${api_code:-}" != "403" ]; then
    echo -e "${RED}ERROR: API not auth-gated (expected 401, got ${api_code:-none})${NC}"
    docker compose ps
    exit 1
fi

# ── Show Status ────────────────────────────────────
echo ""
echo -e "${GREEN}============================================${NC}"
echo -e "${GREEN}  Deployment Complete!${NC}"
echo -e "${GREEN}============================================${NC}"
echo ""
echo -e "${BLUE}Services:${NC}"
docker compose ps
echo ""
echo -e "${BLUE}Frontend:${NC} ${GREEN}http://localhost${FRONTEND_PORT:-:80}${NC}"
echo -e "${BLUE}Backend API:${NC} ${GREEN}http://localhost:8081/api${NC}"
echo ""
echo -e "${YELLOW}Useful Commands:${NC}"
echo -e "  ${BLUE}docker compose logs -f${NC}          View all logs"
echo -e "  ${BLUE}docker compose logs -f backend${NC}   View backend logs"
echo -e "  ${BLUE}docker compose down${NC}              Stop services"
echo -e "  ${BLUE}docker compose up -d${NC}             Start services"
echo ""
