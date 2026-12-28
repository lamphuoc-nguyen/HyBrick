# HyBrick Deployment Stack

This directory contains a production-ish single-host deployment of HyBrick: a Spring
Boot control plane, PostgreSQL for durable state, and nginx as the public entry
point.

## Prerequisites

- A Linux host (or Docker Desktop on macOS/Windows) with Docker Engine 20.10 or
  newer.
- The Docker Compose v2 plugin. Check with `docker compose version`. The legacy
  `docker-compose` v1 binary is not supported.
- Outbound internet access for the initial image pulls and the Maven build.
- A user that can talk to the Docker daemon (`docker info` must succeed).
- `curl` or `wget` on the host, used by the setup script to poll the health
  endpoint.
- Roughly 2 GB of free disk space for images, the PostgreSQL volume, and the build
  cache.
- Optional, for public demo links: the `cloudflared` binary on the Docker host.

## Setup

```bash
cd deploy
./scripts/setup.sh
```

The script is idempotent. It:

1. Verifies that Docker and Docker Compose v2 are available.
2. Creates `deploy/.env` from `deploy/.env.example` if it does not exist yet.
3. Generates a random `HYBRICK_MASTER_KEY` with `openssl rand -base64 32` (falling
   back to a throwaway Alpine container if `openssl` is not installed) when the
   placeholder value is still in place. An existing key is never overwritten.
4. Creates `deploy/nginx/conf.d` and `deploy/nginx/certs`.
5. Runs `docker compose build` and `docker compose up -d`.
6. Polls `http://localhost:8080/actuator/health` until it reports
   `"status":"UP"`, then prints the local URL and next steps.

Run it with shell tracing if you need to see what is happening:

```bash
HYBRICK_SETUP_DEBUG=1 ./scripts/setup.sh
```

If the script file lost its executable bit (for example after a checkout on
Windows), run it with `sh ./scripts/setup.sh` or restore the bit with
`chmod +x scripts/setup.sh`.

## What gets created

| Path | Purpose |
| --- | --- |
| `deploy/.env` | Runtime configuration for every container. Generated from `.env.example`. Contains the master key. |
| `deploy/nginx/conf.d/` | nginx per-site configuration. `hybrick.conf` is the control-plane vhost; the control plane adds generated project server blocks here. |
| `deploy/nginx/certs/` | TLS material. Drop `fullchain.pem` and `privkey.pem` here to enable HTTPS. |
| `hybrick-postgres-data` (volume) | PostgreSQL data. Survives `docker compose down`. |
| `hybrick-build-cache` (volume) | Shared Docker build cache, mounted at `/var/cache/hybrick` in the control plane. |

The stack exposes:

| Service | Address |
| --- | --- |
| Control plane API | `http://localhost:8080` |
| Control plane health | `http://localhost:8080/actuator/health` |
| nginx | `http://localhost` and `https://localhost` (with certificates) |

## Everyday commands

```bash
# Follow the control-plane logs.
docker compose logs -f control-plane

# Show the state of every service.
docker compose ps

# Restart after editing .env.
docker compose up -d

# Stop the stack, keeping the database and build cache.
docker compose down

# Stop the stack and delete the database and build cache as well.
docker compose down -v

# Re-run the setup script after changing .env.example.
./scripts/setup.sh
```

## Pointing it at an existing host domain

1. Set the base domain in `deploy/.env`:

   ```bash
   HYBRICK_PUBLIC_BASE_DOMAIN=apps.example.com
   ```

   A project with the slug `my-app` is then reachable at `my-app.apps.example.com`.

2. Create a DNS wildcard record:

   ```text
   *.apps.example.com.   A   <server-ip>
   ```

   A wildcard `A` record covers every project slug without a DNS record per
   deployment.

3. Put TLS certificates in `deploy/nginx/certs` as `fullchain.pem` and
   `privkey.pem`, then enable the HTTPS block in `deploy/nginx/conf.d/hybrick.conf`
   by removing the comment markers.

4. Open ports 80 and 443 in the host firewall.

5. Apply the changes:

   ```bash
   docker compose up -d
   docker compose exec nginx nginx -t
   docker compose exec nginx nginx -s reload
   ```

If the public domain should point at the control plane itself rather than at
per-project hosts, use the apex domain (`example.com`) in a separate server block
and keep `HYBRICK_PUBLIC_BASE_DOMAIN` for project hosts.

## Application sources

The control plane builds from paths on the Docker host. The stack mounts
`/srv/apps` at the same path inside the control-plane container, so a project whose
`sourcePath` is `/srv/apps/demo` builds `/srv/apps/demo` on the host.

```bash
sudo mkdir -p /srv/apps
sudo chown "$USER":"$USER" /srv/apps
cp -r ./my-app /srv/apps/demo
```

Create the project and deploy it:

```bash
PROJECT_ID=$(curl -s -X POST http://localhost:8080/api/v1/projects \
  -H 'Content-Type: application/json' \
  -d '{"name":"demo","slug":"demo","language":"node","port":3000,"sourcePath":"/srv/apps/demo"}' \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')

curl -s -X POST "http://localhost:8080/api/v1/projects/$PROJECT_ID/deployments"
```

## Troubleshooting

**`docker compose` is not recognized.**
Install the Compose v2 plugin. On Debian and Ubuntu:

```bash
sudo apt-get install -y docker-compose-plugin
```

**The setup script reports that the Docker daemon is unreachable.**
The daemon is either not running or your user is not in the `docker` group. Check
with `docker info`, then log out and back in if you recently added yourself to the
group.

**The control plane never becomes healthy.**
The script prints the last 50 log lines when the health check times out. Common
causes:

- The backend image failed to build. Run `docker compose build control-plane` and
  read the Maven output.
- PostgreSQL is not ready. Check `docker compose logs postgres`. The control plane
  waits for the database health check to pass, so a slow first start is normal.
- The master key in `.env` is not valid base64 for 32 bytes. Generate a fresh one
  with `openssl rand -base64 32`.

**Port 80 or 8080 is already in use.**
Something else on the host is listening. Find it and stop it, or change the host
side of the mapping in `deploy/docker-compose.yml` (for example `"8081:8080"`) and
update the health check URL in `scripts/setup.sh`.

**`nginx` fails to start with "no such file or directory" for the certificates.**
The HTTPS block in `hybrick.conf` is enabled but the certificate files are missing.
Either add `fullchain.pem` and `privkey.pem` to `deploy/nginx/certs` or comment the
HTTPS block out again.

**`nginx -t` reports a syntax error after a deployment.**
This should not happen because HyBrick validates the configuration before reloading
and rolls back on failure. If it happens, inspect `deploy/nginx/conf.d/` for a
generated file, validate it with `docker compose exec nginx nginx -t`, and remove
the offending file. Then reload.

**Tunnels fail with "cloudflared not found".**
The binary must be installed on the Docker host and mounted into the control-plane
container. See `docs/tunnel-demo.md` for the installation commands and for how to
set `HYBRICK_TUNNEL_BINARY` to an absolute path.

**A project builds but returns 502 through nginx.**
The application is probably listening on `127.0.0.1` instead of `0.0.0.0` inside the
container, or the project records the wrong internal port. Check the container logs
through `GET /api/v1/deployments/{id}/logs` and confirm the port in the project
record.

**Builds are slow every time.**
The `hybrick-build-cache` volume was probably removed with `docker compose down -v`.
Recreate it and avoid `-v` in normal shutdowns.

**The database is full or the volume is corrupted.**
Stop the stack and recreate the database volume. This deletes all projects,
deployments, tunnels, and environment variables:

```bash
docker compose down -v
docker compose up -d
```
