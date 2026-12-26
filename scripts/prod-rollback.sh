#!/usr/bin/env bash
set -euo pipefail

# Krikbuzz Live — Production Application Rollback
# Usage: ./scripts/prod-rollback.sh [git_ref]   (default: HEAD~1)

TARGET_REF="${1:-HEAD~1}"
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

cd "$APP_DIR"
PREV_HEAD="$(git rev-parse --short HEAD)"
TARGET_SHA="$(git rev-parse --verify "${TARGET_REF}^{commit}")"

echo "[1/3] Checking out rollback target $TARGET_REF ($TARGET_SHA) from $PREV_HEAD..."
git checkout --detach "$TARGET_SHA"

echo "[2/3] Rebuilding and restarting backend-1, backend-2, and frontend..."
docker compose -p "$PROJECT_NAME" --env-file "$ENV_FILE" -f "$COMPOSE_FILE" \
  up -d --build backend-1 backend-2 frontend

echo "[3/3] Verifying /api/health..."
for _ in $(seq 1 45); do
  if curl -fsS "http://127.0.0.1:${PUBLIC_PORT:-80}/api/health" >/dev/null 2>&1; then
    echo "Rollback to $(git rev-parse --short HEAD) succeeded and /api/health is OK."
    exit 0
  fi
  sleep 2
done

echo "ERROR: Rollback health check failed. Previous commit was $PREV_HEAD." >&2
exit 1
