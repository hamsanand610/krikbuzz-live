#!/usr/bin/env bash
set -euo pipefail

# Krikbuzz Live — Production PostgreSQL Backup
# Usage: ./scripts/prod-backup.sh [output_dir]

PROJECT_NAME="${COMPOSE_PROJECT_NAME:-krikbuzz-live-prod}"
APP_DIR="${APP_DIR:-$(cd "$(dirname "$0")/.." && pwd)}"
ENV_FILE="${ENV_FILE:-$APP_DIR/.env.prod}"
COMPOSE_FILE="${COMPOSE_FILE:-$APP_DIR/docker-compose.prod.yml}"
BACKUP_DIR="${1:-/srv/krikbuzz/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-7}"

if [ ! -f "$ENV_FILE" ]; then
  echo "ERROR: Missing env file $ENV_FILE" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
. "$ENV_FILE"
set +a

DB_USER="${DB_USER:-krikbuzz_app}"
mkdir -p "$BACKUP_DIR"

STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="$BACKUP_DIR/krikbuzz-${STAMP}.sql.gz"
TMP_FILE="${OUT_FILE}.tmp"

docker compose -p "$PROJECT_NAME" --env-file "$ENV_FILE" -f "$COMPOSE_FILE" \
  exec -T postgres pg_dump -U "$DB_USER" --clean --if-exists krikbuzz_live \
  | gzip -9 > "$TMP_FILE"

gzip -t "$TMP_FILE"
mv "$TMP_FILE" "$OUT_FILE"
chmod 600 "$OUT_FILE"

find "$BACKUP_DIR" -maxdepth 1 -name 'krikbuzz-*.sql.gz' -type f -mtime +"$RETENTION_DAYS" -delete

echo "Backup verified: $OUT_FILE ($(wc -c < "$OUT_FILE") bytes)"
