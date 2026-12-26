#!/usr/bin/env bash
set -euo pipefail

# Krikbuzz Live — Production PostgreSQL Restore
# Usage: ./scripts/prod-restore.sh /path/to/krikbuzz-YYYYMMDDTHHMMSSZ.sql.gz

if [ $# -lt 1 ]; then
  echo "Usage: $0 <backup.sql.gz>" >&2
  exit 1
fi

BACKUP_FILE="$1"
if [ ! -s "$BACKUP_FILE" ]; then
  echo "ERROR: Backup file not found or empty: $BACKUP_FILE" >&2
  exit 1
fi

gzip -t "$BACKUP_FILE"

PROJECT_NAME="${COMPOSE_PROJECT_NAME:-krikbuzz-live-prod}"
APP_DIR="${APP_DIR:-$(cd "$(dirname "$0")/.." && pwd)}"
ENV_FILE="${ENV_FILE:-$APP_DIR/.env.prod}"
COMPOSE_FILE="${COMPOSE_FILE:-$APP_DIR/docker-compose.prod.yml}"

if [ ! -f "$ENV_FILE" ]; then
  echo "ERROR: Missing env file $ENV_FILE" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
. "$ENV_FILE"
set +a

DB_USER="${DB_USER:-krikbuzz_app}"

echo "[1/3] Stopping backend replicas to drain database connections..."
docker compose -p "$PROJECT_NAME" --env-file "$ENV_FILE" -f "$COMPOSE_FILE" stop backend-1 backend-2

echo "[2/3] Restoring PostgreSQL database from $BACKUP_FILE..."
gunzip -c "$BACKUP_FILE" | docker compose -p "$PROJECT_NAME" --env-file "$ENV_FILE" -f "$COMPOSE_FILE" \
  exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d krikbuzz_live >/dev/null

echo "[3/3] Restarting backend replicas and verifying health..."
docker compose -p "$PROJECT_NAME" --env-file "$ENV_FILE" -f "$COMPOSE_FILE" start backend-1 backend-2
for _ in $(seq 1 30); do
  if curl -fsS "http://127.0.0.1:${PUBLIC_PORT:-80}/api/health" >/dev/null 2>&1; then
    echo "Restore complete and health check passed."
    exit 0
  fi
  sleep 2
done

echo "ERROR: Health check did not pass within 60s after restore." >&2
exit 1
