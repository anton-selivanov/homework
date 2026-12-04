#!/bin/bash

# Colors for output
GREEN='\033[0;32m'
BLUE='\033[0;34m'
RED='\033[0;31m'
NC='\033[0m' # No Color

echo -e "${GREEN}========================================${NC}"
echo -e "${GREEN}  Homework - Launch Script${NC}"
echo -e "${GREEN}========================================${NC}"
echo ""

# Check if Maven is installed
if ! command -v mvn &> /dev/null; then
    echo -e "${RED}Error: Maven is not installed or not in PATH${NC}"
    echo "Please install Maven to run the backend."
    exit 1
fi

# Check if npm is installed
if ! command -v npm &> /dev/null; then
    echo -e "${RED}Error: npm is not installed or not in PATH${NC}"
    echo "Please install Node.js to run the frontend."
    exit 1
fi

# Kill any existing Spring Boot instances and orphaned processes to prevent port/connection conflicts
echo -e "${BLUE}Checking for existing backend instances...${NC}"

# 1. Find PIDs by ports (Backend: 3001, Frontend: 5173)
PORT_PIDS=$(lsof -ti:3001,5173 2>/dev/null)

# 2. Find PIDs by process name (main class and maven runner)
# We search for the application's main class to catch orphaned processes that are no longer bound to the port
APP_PIDS=$(pgrep -f "com.homework.HomeworkApplication" 2>/dev/null)
MAVEN_PIDS=$(pgrep -f "spring-boot:run" 2>/dev/null)

# Combine all found PIDs and remove duplicates
ALL_PIDS=$(echo "$PORT_PIDS $APP_PIDS $MAVEN_PIDS" | tr ' ' '\n' | sort -u | grep -v '^$')

if [ -n "$ALL_PIDS" ]; then
  echo -e "${RED}  Found existing backend processes, killing them...${NC}"
  echo "$ALL_PIDS" | xargs kill -9 2>/dev/null
  sleep 2
  echo -e "${GREEN}  Old instances stopped.${NC}"
else
  echo -e "${GREEN}  No existing instances found.${NC}"
fi

# Guard: both ports must actually be free (the kill above may miss an unrelated holder).
for PORT in 3001 5173; do
  PIDS=$(lsof -ti:"$PORT" 2>/dev/null)
  if [ -n "$PIDS" ]; then
    echo -e "${RED}Error: port ${PORT} is still in use by PID(s): $(echo $PIDS | tr '\n' ' ')${NC}"
    echo "  Free it (kill those PIDs) or change the port, then re-run ./start.sh"
    exit 1
  fi
done
echo ""

# Dev-only JWT signing key. start.sh is committed (no literal secret in it) — we generate
# one at boot. Production sets JWT_SECRET via .env; application.properties has no default.
export JWT_SECRET="${JWT_SECRET:-$(openssl rand -hex 32)}"

echo -e "${BLUE}Starting Backend (Spring Boot) on port 3001...${NC}"
cd backend
# Seeding is off by default (D25 — the app launches without seeding); the dev
# launcher opts in so the dev database still gets the sample accounts and content.
mvn spring-boot:run -Dspring-boot.run.arguments="--app.seed.enabled=true" &
BACKEND_PID=$!
cd ..
echo ""

# Wait for Spring Boot to fully initialize (JPA, controllers, etc.)
echo -e "${BLUE}Waiting for backend to fully start...${NC}"
WAIT_COUNT=0
MAX_WAIT=60
while [ $WAIT_COUNT -lt $MAX_WAIT ]; do
  if curl -s http://localhost:3001/api/post >/dev/null 2>&1; then
    echo -e "${GREEN}Backend is ready! (${WAIT_COUNT}s)${NC}"
    break
  fi
  WAIT_COUNT=$((WAIT_COUNT + 1))
  echo -e "${BLUE}  Waiting for backend... ${WAIT_COUNT}s${NC}"
  sleep 1
done

if [ $WAIT_COUNT -eq $MAX_WAIT ]; then
  echo -e "${RED}Error: Backend did not become ready within ${MAX_WAIT}s.${NC}"
  echo "  Check the Spring Boot output above (common causes: DB down, port in use, build error)."
  kill "$BACKEND_PID" 2>/dev/null
  lsof -ti:3001 2>/dev/null | xargs kill 2>/dev/null
  exit 1
fi
echo ""

echo -e "${BLUE}Starting Frontend (Vite) on port 5173...${NC}"
cd frontend

# Guard: ensure frontend deps are installed (prevents "vite: command not found").
if [ ! -x node_modules/.bin/vite ]; then
  echo -e "${BLUE}  node_modules missing — running 'npm ci' to install dependencies...${NC}"
  if ! npm ci; then
    echo -e "${RED}Error: 'npm ci' failed. See output above, then re-run ./start.sh${NC}"
    exit 1
  fi
  if [ ! -x node_modules/.bin/vite ]; then
    echo -e "${RED}Error: vite is still not available after 'npm ci'.${NC}"
    exit 1
  fi
fi

npm run dev &
FRONTEND_PID=$!
cd ..

# Guard: the dev server must actually be serving before we claim success.
FE_WAIT=0
MAX_FE_WAIT=30
FE_READY=0
while [ $FE_WAIT -lt $MAX_FE_WAIT ]; do
  if curl -sf -o /dev/null http://localhost:5173/ 2>/dev/null; then
    FE_READY=1
    break
  fi
  FE_WAIT=$((FE_WAIT + 1))
  sleep 1
done
if [ "$FE_READY" -ne 1 ]; then
  echo -e "${RED}Error: Frontend did not start on http://localhost:5173 within ${MAX_FE_WAIT}s.${NC}"
  echo "  Check the Vite output above (common causes: dependency/build error, port in use)."
  kill "$FRONTEND_PID" 2>/dev/null
  lsof -ti:5173 2>/dev/null | xargs kill 2>/dev/null
  exit 1
fi
echo ""

# Clean up both children (and anything on their ports) if the user hits Ctrl+C.
trap 'kill "$BACKEND_PID" "$FRONTEND_PID" 2>/dev/null; lsof -ti:3001 2>/dev/null | xargs kill 2>/dev/null; lsof -ti:5173 2>/dev/null | xargs kill 2>/dev/null' INT TERM

# Best-effort LAN IP so the printed URL works from other devices on the network.
LAN_IP=$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || echo "<this-mac-ip>")

echo -e "${GREEN}========================================${NC}"
echo -e "${GREEN}  Services Started${NC}"
echo -e "${GREEN}========================================${NC}"
echo -e "${BLUE}Backend:${NC}   http://localhost:3001  (LAN: http://${LAN_IP}:3001)"
echo -e "${BLUE}Frontend:${NC}  http://localhost:5173 (LAN: http://${LAN_IP}:5173)"
echo -e "${BLUE}On your phone (same Wi-Fi), open: http://${LAN_IP}:5173${NC}"
echo ""
echo -e "${GREEN}Press Ctrl+C to stop all services${NC}"
echo ""

# Wait for background processes
wait
