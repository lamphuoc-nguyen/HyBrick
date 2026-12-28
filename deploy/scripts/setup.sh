#!/usr/bin/env bash
set -euo pipefail

# HyBrick setup script — idempotent.
# Verifies Docker, creates .env, generates a master key, builds and starts the stack.

# --- Configuration -----------------------------------------------------------
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DEPLOY_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
ENV_FILE="${DEPLOY_DIR}/.env"
ENV_EXAMPLE="${DEPLOY_DIR}/.env.example"
NGINX_CONF_DIR="${DEPLOY_DIR}/nginx/conf.d"
NGINX_CERTS_DIR="${DEPLOY_DIR}/nginx/certs"

# --- Helpers -----------------------------------------------------------------
log() { printf '[hybrick-setup] %s\n' "$*"; }
err() { printf '[hybrick-setup][ERROR] %s\n' "$*" >&2; }

# --- 1. Verify prerequisites ------------------------------------------------
log "Checking Docker..."
if ! docker info >/dev/null 2>&1; then
  err "Docker daemon is not reachable. Start Docker and ensure your user can talk to it."
  exit 1
fi

log "Checking Docker Compose v2..."
if ! docker compose version >/dev/null 2>&1; then
  err "Docker Compose v2 plugin is not installed. Install it and try again."
  exit 1
fi

# --- 2. Create .env from .env.example ---------------------------------------
if [[ ! -f "${ENV_FILE}" ]]; then
  if [[ -f "${ENV_EXAMPLE}" ]]; then
    log "Creating .env from .env.example..."
    cp "${ENV_EXAMPLE}" "${ENV_FILE}"
  else
    err ".env.example not found. Cannot create .env."
    exit 1
  fi
else
  log ".env already exists, leaving it unchanged."
fi

# --- 3. Generate master key if placeholder -------------------------------
if grep -q 'your_aes_secret_key' "${ENV_FILE}" 2>/dev/null || ! grep -q 'HYBRICK_MASTER_KEY=' "${ENV_FILE}" 2>/dev/null; then
  if command -v openssl >/dev/null 2>&1; then
    MASTER_KEY="$(openssl rand -base64 32)"
  elif docker run --rm alpine:3.21 sh -c 'apk add -q openssl >/dev/null 2>&1 && openssl rand -base64 32' >/dev/null 2>&1; then
    MASTER_KEY="$(docker run --rm alpine:3.21 sh -c 'apk add -q openssl >/dev/null 2>&1 && openssl rand -base64 32')"
  else
    err "Cannot generate a master key: neither openssl nor Docker+alpine is available."
    exit 1
  fi
  # Replace the placeholder line or append if missing
  if grep -q 'HYBRICK_MASTER_KEY=' "${ENV_FILE}"; then
    sed -i "s|HYBRICK_MASTER_KEY=.*|HYBRICK_MASTER_KEY=${MASTER_KEY}|" "${ENV_FILE}"
  else
    echo "HYBRICK_MASTER_KEY=${MASTER_KEY}" >> "${ENV_FILE}"
  fi
  log "Generated new master key in .env."
else
  log "Master key already present in .env."
fi

# --- 4. Create nginx directories ------------------------------------------
mkdir -p "${NGINX_CONF_DIR}" "${NGINX_CERTS_DIR}"
log "Created ${NGINX_CONF_DIR} and ${NGINX_CERTS_DIR}."

# --- 5. Build and start ----------------------------------------------------
log "Building images..."
docker compose build

log "Starting services..."
docker compose up -d

# --- 6. Poll health endpoint -----------------------------------------------
HEALTH_URL="http://localhost:8080/actuator/health"
log "Waiting for control plane to become healthy at ${HEALTH_URL}..."
for i in $(seq 1 60); do
  if curl -sf "${HEALTH_URL}" >/dev/null 2>&1; then
    log "Control plane is healthy."
    log ""
    log "HyBrick is running."
    log "  Control plane API: http://localhost:8080"
    log "  Control plane health: http://localhost:8080/actuator/health"
    log "  nginx (public): http://localhost"
    log ""
    log "Next steps:"
    log "  1. Create a project: curl -X POST http://localhost:8080/api/v1/projects \\"
    log "       -H 'Content-Type: application/json' -d '{\"name\":\"demo\",\"slug\":\"demo\",\"sourcePath\":\"/tmp\",\"cpuCores\":0.5,\"memoryLimitMb\":256}'"
    log "  2. Deploy it: curl -X POST http://localhost:8080/api/v1/projects/\$(curl -s http://localhost:8080/api/v1/projects | python3 -c 'import json,sys;print(json.load(sys.stdin)[0][\"id\"])')/deployments"
    exit 0
  fi
  if [[ $((i % 10)) -eq 0 ]]; then
    log "  ...still waiting (${i}s elapsed)"
  fi
  sleep 1
done

err "Control plane did not become healthy within 60 seconds."
err "Last 50 log lines:"
docker compose logs --tail=50 control-plane 2>/dev/null || true
exit 1
