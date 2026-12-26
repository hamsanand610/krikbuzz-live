#!/usr/bin/env bash
set -euo pipefail

# Krikbuzz Live — AWS EC2 Ubuntu 24.04 LTS Production Bootstrap (INR 0 / Docker Compose)
# Run on the provisioned EC2 instance (not on developer laptop).

REPO_URL="${REPO_URL:-https://github.com/hamsanand610/krikbuzz-live.git}"
APP_DIR="${APP_DIR:-/opt/krikbuzz-live}"
MODELS_DIR="${MODELS_DIR:-/srv/krikbuzz/models}"
BACKUP_DIR="${BACKUP_DIR:-/srv/krikbuzz/backups}"
MODEL_FILE="qwen2.5-0.5b-instruct-q4_k_m.gguf"
MODEL_URL="https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf"
PUBLIC_ORIGIN="${PUBLIC_ORIGIN:-}"

echo "[1/6] Installing Docker Engine + Compose plugin + curl + jq + openssl..."
sudo apt-get update -qq
sudo apt-get install -y -qq ca-certificates curl gnupg jq openssl git python3
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

echo "[2/6] Configuring log rotation and persistent directories..."
sudo mkdir -p "$APP_DIR" "$MODELS_DIR" "$BACKUP_DIR" /etc/docker
sudo chown -R "$USER:$USER" "$APP_DIR" "$MODELS_DIR" "$BACKUP_DIR"
if [ ! -f /etc/docker/daemon.json ]; then
  echo '{"log-driver":"json-file","log-opts":{"max-size":"10m","max-file":"3"}}' | sudo tee /etc/docker/daemon.json >/dev/null
  sudo systemctl restart docker
fi

echo "[3/6] Cloning or updating Krikbuzz Live repository..."
if [ ! -d "$APP_DIR/.git" ]; then
  git clone --branch main --single-branch "$REPO_URL" "$APP_DIR"
else
  git -C "$APP_DIR" fetch origin && git -C "$APP_DIR" checkout main && git -C "$APP_DIR" pull --ff-only origin main
fi

echo "[4/6] Provisioning official Qwen2.5-0.5B-Instruct Q4_K_M model (read-only mount)..."
if [ ! -s "$MODELS_DIR/$MODEL_FILE" ]; then
  curl -fL --retry 3 -o "$MODELS_DIR/$MODEL_FILE.tmp" "$MODEL_URL"
  mv "$MODELS_DIR/$MODEL_FILE.tmp" "$MODELS_DIR/$MODEL_FILE"
fi
sha256sum "$MODELS_DIR/$MODEL_FILE" > "$MODELS_DIR/$MODEL_FILE.sha256"

echo "[5/6] Generating independent production secrets (.env.prod, mode 600)..."
cd "$APP_DIR"
if [ ! -f .env.prod ]; then
  DB_PASS=$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | head -c 28)
  REDIS_PASS=$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | head -c 28)
  JWT_SEC=$(openssl rand -base64 32)
  # Generate ECDSA P-256 VAPID keypair using Node/Docker or openssl
  VAPID_PEM=$(mktemp)
  openssl ecparam -name prime256v1 -genkey -noout -out "$VAPID_PEM"
  VAPID_PUB=$(openssl ec -in "$VAPID_PEM" -pubout -outform DER 2>/dev/null | tail -c 65 | base64 -w0 | tr '+/' '-_' | tr -d '=')
  VAPID_PRIV=$(openssl ec -in "$VAPID_PEM" -outform DER 2>/dev/null | sed -n 's/.*//;p' >/dev/null; python3 -c "
import subprocess, base64, sys
der = subprocess.check_output(['openssl', 'ec', '-in', '$VAPID_PEM', '-outform', 'DER'], stderr=subprocess.DEVNULL)
# ECPrivateKey: OCTET STRING 32 bytes starts after 0x04 0x20
idx = der.find(b'\x04\x20')
raw = der[idx+2:idx+34]
print(base64.urlsafe_b64encode(raw).decode().rstrip('='))
")
  rm -f "$VAPID_PEM"
  ORIGINS="${PUBLIC_ORIGIN:-http://127.0.0.1:80}"
  cat > .env.prod <<EOF
DB_USER=krikbuzz_app
DB_PASSWORD=$DB_PASS
REDIS_ENABLED=true
REDIS_PASSWORD=$REDIS_PASS
JWT_SECRET=$JWT_SEC
SIMULATOR_ENABLED=true
MODELS_DIR=$MODELS_DIR
LLAMA_MODEL_FILE=$MODEL_FILE
LLAMA_CPP_MODEL=Qwen2.5-0.5B-Instruct-Q4_K_M
BIND_ADDR=0.0.0.0
PUBLIC_PORT=80
WS_ALLOWED_ORIGINS=$ORIGINS
VAPID_PUBLIC_KEY=$VAPID_PUB
VAPID_PRIVATE_KEY=$VAPID_PRIV
VAPID_SUBJECT=mailto:admin@krikbuzz.local
EOF
  chmod 600 .env.prod
fi

echo "[6/6] Starting 6-container production stack and daily backup cron..."
sudo docker compose -p krikbuzz-live-prod --env-file .env.prod -f docker-compose.prod.yml up -d --build
(crontab -l 2>/dev/null | grep -v krikbuzz-backup; echo "15 2 * * * sudo docker compose -p krikbuzz-live-prod --env-file $APP_DIR/.env.prod -f $APP_DIR/docker-compose.prod.yml exec -T postgres pg_dump -U krikbuzz_app krikbuzz_live | gzip > $BACKUP_DIR/krikbuzz-\$(date +\%F).sql.gz && find $BACKUP_DIR -name '*.sql.gz' -mtime +7 -delete") | crontab -
echo "Bootstrap complete. Verify: curl -fsS http://127.0.0.1/api/health"
