#!/bin/bash
# Homework - Database Backup Script
# Usage: ./scripts/backup-db.sh
# This script connects to the Docker Compose PostgreSQL instance and creates a backup.

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKUP_DIR="$PROJECT_DIR/backups"
TIMESTAMP=$(date +%Y%m%d_%H%M%S)
BACKUP_FILE="$BACKUP_DIR/backup_$TIMESTAMP.sql"

# Ensure backup directory exists
mkdir -p "$BACKUP_DIR"

echo "=== Homework DB Backup ==="
echo "Timestamp: $TIMESTAMP"
echo "Backup file: $BACKUP_FILE"

# Check if docker compose is available
if ! command -v docker compose &> /dev/null; then
    echo "ERROR: docker compose is not installed or not in PATH"
    exit 1
fi

# Check if the db container is running
if ! docker compose -f "$PROJECT_DIR/docker-compose.yml" ps | grep -q "db.*Up"; then
    echo "ERROR: The 'db' container is not running."
    echo "Start it with: cd $PROJECT_DIR && docker compose up -d"
    exit 1
fi

# Create backup using pg_dump
docker compose -f "$PROJECT_DIR/docker-compose.yml" exec -T db \
    pg_dump -U "$DB_USER" appdb > "$BACKUP_FILE"

echo "Backup completed successfully!"
echo "File: $BACKUP_FILE"
echo "Size: $(du -h "$BACKUP_FILE" | cut -f1)"
echo ""
echo "To restore: docker compose exec -T db psql -U studyuser appdb < $BACKUP_FILE"
