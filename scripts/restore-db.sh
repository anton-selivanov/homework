#!/bin/bash
# Homework - Database Restore Script
# Usage: ./scripts/restore-db.sh [backup_file.sql]
# If no argument is provided, it will restore the latest backup.

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

# Determine backup file
if [ -n "$1" ]; then
    BACKUP_FILE="$1"
else
    BACKUP_DIR="$PROJECT_DIR/backups"
    BACKUP_FILE=$(ls -t "$BACKUP_DIR"/backup_*.sql 2>/dev/null | head -1)
    if [ -z "$BACKUP_FILE" ]; then
        echo "ERROR: No backup files found in $BACKUP_DIR"
        echo "Usage: $0 [path/to/backup.sql]"
        exit 1
    fi
fi

# Check if backup file exists
if [ ! -f "$BACKUP_FILE" ]; then
    echo "ERROR: Backup file not found: $BACKUP_FILE"
    exit 1
fi

echo "=== Homework DB Restore ==="
echo "Backup file: $BACKUP_FILE"
echo "Project dir: $PROJECT_DIR"
echo ""

# Warn user
echo "WARNING: This will OVERWRITE the current database!"
echo "Are you sure? Type 'YES' to confirm:"
read -r confirm
if [ "$confirm" != "YES" ]; then
    echo "Restore cancelled."
    exit 0
fi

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

# Restore database
echo "Restoring database from $BACKUP_FILE ..."
cat "$BACKUP_FILE" | docker compose -f "$PROJECT_DIR/docker-compose.yml" exec -T db \
    psql -U "$DB_USER" appdb

echo ""
echo "Restore completed successfully!"
echo "Verify with: docker compose exec db psql -U studyuser -d appdb -c '\l'"
