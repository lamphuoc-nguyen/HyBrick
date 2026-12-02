#!/usr/bin/env sh
#
# HyBrick one-click setup.
#
# Creates deploy/.env (if missing), generates a master key, prepares the nginx
# directories, builds and starts the stack, then waits for the control plane to
# report healthy.
#
# Usage:
#   ./scripts/setup.sh
#
# Optional:
#   HYBRICK_SETUP_DEBUG=1 ./scripts/setup.sh   # run with shell tracing
#
set -eu

if [ "${HYBRICK_SETUP_DEBUG:-0}" = "1" ]; then
    set -x
fi

SCRIPT_DIR=$(CDPATH= cd "$(dirname "$0")" && pwd)
DEPLOY_DIR=$(CDPATH= cd "$SCRIPT_DIR/.." && pwd)
ENV_FILE="$DEPLOY_DIR/.env"
ENV_EXAMPLE="$DEPLOY_DIR/.env.example"

HEALTH_URL="http://localhost:8080/actuator/health"
HEALTH_TIMEOUT_SECONDS=180
HEALTH_INTERVAL_SECONDS=3

log() {
    printf '%s\n' "$*"
}

fail() {
    printf 'error: %s\n' "$*" >&2
    exit 1
}

# ---------------------------------------------------------------------------
# 1. Prerequisites
# ---------------------------------------------------------------------------

command -v docker >/dev/null 2>&1 || fail "docker is not installed or not on PATH. Install Docker Engine 20.10+ and try again."

if ! docker info >/dev/null 2>&1; then
    fail "the Docker daemon is not reachable. Start Docker and make sure your user can talk to it (docker info must succeed)."
fi

if docker compose version >/dev/null 2>&1; then
    COMPOSE="docker compose"
elif command -v docker-compose >/dev/null 2>&1; then
    fail "only the legacy 'docker-compose' v1 binary was found. HyBrick requires Docker Compose v2 (the 'docker compose' subcommand)."
else
    fail "docker compose v2 was not found. Install the Docker Compose v2 plugin and try again."
fi

log "Using: $($COMPOSE version --short 2>/dev/null || echo 'docker compose')"

# ---------------------------------------------------------------------------
# 2. Environment file
# ---------------------------------------------------------------------------

[ -f "$ENV_EXAMPLE" ] || fail "missing template $ENV_EXAMPLE. The deploy directory looks incomplete."

if [ -f "$ENV_FILE" ]; then
    log "Keeping existing $ENV_FILE"
else
    cp "$ENV_EXAMPLE" "$ENV_FILE"
    log "Created $ENV_FILE from .env.example"
fi

# ---------------------------------------------------------------------------
# 3. Master key
# ---------------------------------------------------------------------------

generate_master_key() {
    if command -v openssl >/dev/null 2>&1; then
        openssl rand -base64 32
        return 0
    fi
    if command -v docker >/dev/null 2>&1; then
        docker run --rm alpine:3.20 sh -c 'apk add --no-cache openssl >/dev/null 2>&1 && openssl rand -base64 32' 2>/dev/null && return 0
    fi
    return 1
}

current_key=$(sed -n 's/^HYBRICK_MASTER_KEY=//p' "$ENV_FILE" | head -n 1)

if [ -z "$current_key" ] || [ "$current_key" = "CHANGE_ME_openssl_rand_base64_32" ]; then
    log "Generating a random HYBRICK_MASTER_KEY"
    new_key=$(generate_master_key || true)
    [ -n "$new_key" ] || fail "could not generate a master key. Install openssl or generate one manually with 'openssl rand -base64 32' and put it in $ENV_FILE as HYBRICK_MASTER_KEY."
    tmp_file="$ENV_FILE.tmp.$$"
    sed "s|^HYBRICK_MASTER_KEY=.*|HYBRICK_MASTER_KEY=$new_key|" "$ENV_FILE" > "$tmp_file"
    mv "$tmp_file" "$ENV_FILE"
    log "Master key stored in $ENV_FILE"
else
    log "HYBRICK_MASTER_KEY is already set, leaving it untouched"
fi

# ---------------------------------------------------------------------------
# 4. Directories
# ---------------------------------------------------------------------------

mkdir -p "$DEPLOY_DIR/nginx/conf.d" "$DEPLOY_DIR/nginx/certs"
log "Ensured nginx/conf.d and nginx/certs exist"

# ---------------------------------------------------------------------------
# 5. Build and start
# ---------------------------------------------------------------------------

cd "$DEPLOY_DIR"

log "Building images"
$COMPOSE build

log "Starting the stack"
$COMPOSE up -d

# ---------------------------------------------------------------------------
# 6. Wait for health
# ---------------------------------------------------------------------------

if command -v curl >/dev/null 2>&1; then
    fetch_health() {
        curl -fsS --max-time 5 "$HEALTH_URL" 2>/dev/null || true
    }
elif command -v wget >/dev/null 2>&1; then
    fetch_health() {
        wget -q -T 5 -O - "$HEALTH_URL" 2>/dev/null || true
    }
else
    fail "neither curl nor wget is available on this machine, so the health check cannot be performed. Install one of them and re-run the script."
fi

is_healthy() {
    body=$(fetch_health)
    case "$body" in
        *'"status":"UP"'*) return 0 ;;
        *) return 1 ;;
    esac
}

log "Waiting for the control plane to become healthy at $HEALTH_URL"
elapsed=0
while [ "$elapsed" -lt "$HEALTH_TIMEOUT_SECONDS" ]; do
    if is_healthy; then
        log "Control plane is healthy"
        break
    fi
    sleep "$HEALTH_INTERVAL_SECONDS"
    elapsed=$((elapsed + HEALTH_INTERVAL_SECONDS))
done

if ! is_healthy; then
    log "The control plane did not become healthy within ${HEALTH_TIMEOUT_SECONDS}s."
    log "Recent logs:"
    $COMPOSE logs --tail 50 control-plane || true
    fail "setup did not complete. Inspect the logs above and re-run './scripts/setup.sh' once the issue is fixed."
fi

# ---------------------------------------------------------------------------
# 7. Summary
# ---------------------------------------------------------------------------

base_domain=$(sed -n 's/^HYBRICK_PUBLIC_BASE_DOMAIN=//p' "$ENV_FILE" | head -n 1)
[ -n "$base_domain" ] || base_domain="localhost"

cat <<EOF

HyBrick is running.

  Control plane API : http://localhost:8080
  Health endpoint   : $HEALTH_URL
  nginx             : http://localhost (https://localhost with certificates in nginx/certs)
  Public base domain: $base_domain

Next steps:

  1. Create a project:
       curl -X POST http://localhost:8080/api/v1/projects \\
         -H 'Content-Type: application/json' \\
         -d '{"name":"demo","slug":"demo","language":"node","port":3000,"sourcePath":"/srv/apps/demo"}'

  2. Deploy it:
       curl -X POST http://localhost:8080/api/v1/projects/<project-id>/deployments

  3. Follow the logs:
       curl -N http://localhost:8080/api/v1/deployments/<deployment-id>/logs

  4. Put your application sources in /srv/apps on the Docker host.

  5. Open a public demo link (requires HYBRICK_TUNNEL_ENABLED=true and the
     cloudflared binary):
       curl -X POST http://localhost:8080/api/v1/projects/<project-id>/tunnel

Useful commands:

  $COMPOSE logs -f control-plane
  $COMPOSE ps
  $COMPOSE down

See deploy/README.md for the full guide.
EOF
