#!/bin/bash

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
NC='\033[0m' # No Color

echo -e "${RED}========================================${NC}"
echo -e "${RED}  Stopping Homework Services${NC}"
echo -e "${RED}========================================${NC}"
echo ""

# Kill Frontend by port
FRONTEND_PID=$(lsof -ti :5173 2>/dev/null)
if [ -n "$FRONTEND_PID" ]; then
    echo "Killing frontend process on port 5173 (PID: $FRONTEND_PID)"
    echo "$FRONTEND_PID" | xargs kill -9 2>/dev/null
fi

# Kill Backend by port and process name to clean up orphaned instances
PORT_PIDS=$(lsof -ti :3001 2>/dev/null)
APP_PIDS=$(pgrep -f "com.homework.HomeworkApplication" 2>/dev/null)
MAVEN_PIDS=$(pgrep -f "spring-boot:run" 2>/dev/null)

ALL_BACKEND_PIDS=$(echo "$PORT_PIDS $APP_PIDS $MAVEN_PIDS" | tr ' ' '\n' | sort -u | grep -v '^$')

if [ -n "$ALL_BACKEND_PIDS" ]; then
    echo "Killing backend processes (PIDs: $ALL_BACKEND_PIDS)"
    echo "$ALL_BACKEND_PIDS" | xargs kill -9 2>/dev/null
fi

echo ""
echo -e "${GREEN}All services stopped.${NC}"
