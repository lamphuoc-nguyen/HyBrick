# Public Tunnel Demo Guide

HyBrick can expose a running project to the public internet through a Cloudflare
**quick tunnel**. The project gets a temporary `https://<random>.trycloudflare.com`
URL that anyone on the internet can open, without a DNS record, without a domain, and
without a Cloudflare account.

This is the fastest way to hand someone a link to a running app. It is also the
easiest way to accidentally publish something you did not mean to publish. Read [Security caveats](#security-caveats) before you use it.

> **Current implementation status** — this document describes the target tunnel feature.
> In the current version, `GET /api/v1/tunnels`, `POST /api/v1/projects/{id}/tunnel`,
> and `DELETE /api/v1/tunnels/{sessionId}` are implemented. Tunnel creation starts a
> cloudflared quick tunnel process, parses the public URL from its output, and returns
> it with the session id and expiry. TTL sweeps and the concurrency guard are enforced.
> The cloudflared binary must be installed on the host and `HYBRICK_TUNNEL_ENABLED=true`
> must be set; otherwise the endpoints report `{"enabled": false}`. The prerequisite
> steps below apply when building or operating this feature.

- [Prerequisites](#prerequisites)
- [The flow](#the-flow)
- [TTL and concurrency semantics](#ttl-and-concurrency-semantics)
- [Opening a tunnel](#opening-a-tunnel)
- [Stopping a tunnel](#stopping-a-tunnel)
- [Security caveats](#security-caveats)
- [Putting basic auth in front](#putting-basic-auth-in-front)
- [Troubleshooting](#troubleshooting)

---

## Prerequisites

1. **The `cloudflared` binary must be installed on the Docker host** (the machine
   running the Docker daemon, not necessarily the control-plane container).

   Linux amd64:

   ```bash
   curl -fsSL https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-amd64 \
     -o /usr/local/bin/cloudflared
   chmod +x /usr/local/bin/cloudflared
   cloudflared --version
   ```

   Linux arm64:

   ```bash
   curl -fsSL https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-arm64 \
     -o /usr/local/bin/cloudflared
   chmod +x /usr/local/bin/cloudflared
   cloudflared --version
   ```

   macOS:

   ```bash
   brew install cloudflared
   cloudflared --version
   ```

   Windows (PowerShell):

   ```powershell
   winget install --id Cloudflare.cloudflared
   cloudflared --version
   ```

   Alternatively, set `HYBRICK_TUNNEL_BINARY` to the full path of the binary if it is
   not on `PATH`.

2. **Tunnels must be enabled in the control plane.**

   ```bash
   HYBRICK_TUNNEL_ENABLED=true
   HYBRICK_TUNNEL_BINARY=cloudflared
   HYBRICK_TUNNEL_TTL_MINUTES=60
   HYBRICK_TUNNEL_MAX_ACTIVE=3
   ```

   `HYBRICK_TUNNEL_ENABLED` defaults to `false`. With tunnels disabled, the tunnel
   endpoints refuse to open a tunnel instead of failing later on a missing binary.

3. **A running deployment.** A tunnel points at a project that is already `RUNNING`.
   Opening a tunnel for a project whose deployment is still building will fail with a
   "container not ready" error.

4. **The container's port must be reachable from the host.** Quick tunnels forward to
   a host address and port. If the app container publishes its port to the host (for
   example `127.0.0.1:31000`), the tunnel targets that published port.

---

## The flow

1. `POST /api/v1/projects/{id}/tunnel` creates a tunnel record and starts a
   `cloudflared` process against the project's published port.
2. `cloudflared` contacts Cloudflare's edge, is assigned a random hostname, and prints
   the public URL on its standard output.
3. HyBrick parses that URL out of the process output and returns it in the HTTP
   response, together with the tunnel id and the expiry timestamp.
4. The tunnel stays active until it is stopped explicitly, until the TTL expires, or
   until the control plane is restarted.
5. When the tunnel ends for any reason, the `cloudflared` process is terminated and the
   record is marked `STOPPED` or `EXPIRED`.

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API
    participant T as tunnel package
    participant CF as cloudflared
    participant E as Cloudflare edge
    participant App as app container

    C->>A: POST /projects/{id}/tunnel
    A->>T: create tunnel (guard check, TTL set)
    T->>CF: cloudflared tunnel --url http://host:port
    CF->>E: register outbound connection
    E-->>CF: assign random hostname
    CF-->>T: print public URL
    T-->>A: {id, publicUrl, expiresAt}
    A-->>C: 201 Created
    E->>App: forward HTTP traffic
```

---

## TTL and concurrency semantics

### TTL

Every tunnel is created with `expiresAt = now + HYBRICK_TUNNEL_TTL_MINUTES`. The
default is 60 minutes.

- A sweeper checks the active tunnels periodically and stops the ones whose expiry has
  passed, marking them `EXPIRED`.
- The TTL is a hard limit: it is not extended by traffic and not reset by restarting
  the control plane.
- The expiry timestamp is returned in the tunnel response and shown by
  `GET /api/v1/tunnels`, so you always know how long a link stays alive.

Set a short TTL for a live demo and a longer one for a link you intend to share:

```bash
HYBRICK_TUNNEL_TTL_MINUTES=15
```

### Concurrency guard

At most `HYBRICK_TUNNEL_MAX_ACTIVE` tunnels (default: 3) may be `ACTIVE` at the same
time on one control plane.

- The limit is checked and enforced atomically when a tunnel is created, so several
  simultaneous requests cannot exceed it.
- A request that would exceed the limit is rejected immediately with a conflict
  response. It is not queued and it does not evict an existing tunnel.
- Stopping a tunnel frees a slot right away; the next request can then take it.

Raise the limit if you need more simultaneous demos:

```bash
HYBRICK_TUNNEL_MAX_ACTIVE=10
```

Every quick tunnel consumes a Cloudflare edge connection, so keep the limit modest.

---

## Opening a tunnel

The project must have a `RUNNING` deployment first.

```bash
# 1. Create the project.
PROJECT_ID=$(curl -s -X POST http://localhost:8080/api/v1/projects \
  -H 'Content-Type: application/json' \
  -d '{
    "name": "demo-app",
    "slug": "demo-app",
    "language": "node",
    "port": 3000,
    "cpuCores": 0.5,
    "memoryLimitMb": 256,
    "sourcePath": "/srv/apps/demo-app"
  }' | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')

# 2. Deploy it.
DEPLOYMENT_ID=$(curl -s -X POST "http://localhost:8080/api/v1/projects/$PROJECT_ID/deployments" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')

# 3. Wait until the deployment is RUNNING.
until [ "$(curl -s "http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["state"])')" = "RUNNING" ]; do
  sleep 2
done

# 4. Open the tunnel.
curl -s -X POST "http://localhost:8080/api/v1/projects/$PROJECT_ID/tunnel"
```

Response:

```json
{
  "id": "8c1f0f0e-3d3e-4f2a-9b1a-5f0f2b6f1a22",
  "projectId": "b3d5a9c1-1b2c-4d3e-8f90-a1b2c3d4e5f6",
  "deploymentId": "f2e6d7c8-9a0b-4c1d-8e2f-3a4b5c6d7e8f",
  "publicUrl": "https://quiet-piano-1234.trycloudflare.com",
  "status": "ACTIVE",
  "expiresAt": "2026-12-01T14:30:00Z"
}
```

Verify the link from the same machine:

```bash
curl -s -I https://quiet-piano-1234.trycloudflare.com
```

List the active tunnels:

```bash
curl -s http://localhost:8080/api/v1/tunnels
```

---

## Stopping a tunnel

```bash
curl -s -X DELETE http://localhost:8080/api/v1/tunnels/$TUNNEL_ID
```

The response confirms the tunnel is `STOPPED`, and the `cloudflared` process is
terminated. The public URL stops resolving shortly afterwards (Cloudflare may take a
few seconds to drop the edge route).

Stopping the deployment also invalidates any tunnel pointing at it:

```bash
curl -s -X POST "http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID/stop"
```

---

## Security caveats

A quick tunnel is a **public, unauthenticated URL**. Read this before sharing one.

- **The entire app is public.** Anyone who has the URL can read the app and interact
  with it. There is no account, no token, and no access list.
- **No authentication by default.** HyBrick does not put auth in front of a tunnel.
  If your app has an admin panel, a database console, or internal APIs, anyone can
  reach them through the link.
- **The data you inject is public.** Environment variables, files bundled into the
  image, and anything the app writes to a shared volume are reachable.
- **URLs are guessable only by luck, but they are not secret.** The hostname is random,
  so it is not trivially discoverable. Treat it as a weak secret, not as access control.
- **No TLS termination on your side.** Cloudflare terminates TLS and forwards HTTP to
  your container. Traffic between the edge and your host is not encrypted by HyBrick.
- **The URL is logged.** The tunnel URL appears in the control-plane logs and in
  `GET /api/v1/tunnels`. Anyone with access to those logs has the link.
- **Quick tunnels are for demos.** Cloudflare's quick tunnel service carries no
  availability guarantee, no uptime commitment, and no abuse protection tuned for
  production traffic. A link can be revoked by Cloudflare at any time.

**Use tunnels for demos only.** For anything that matters, publish the project through
the HyBrick nginx proxy on your own domain and put proper authentication in front of
it.

---

## Putting basic auth in front

Two practical options for protecting a tunnel target.

### Option A: basic auth inside the application

Add an auth layer to the app itself (for example, Spring Security
`httpBasic()`), reading credentials from environment variables. This is the most
robust option because the check happens in the app:

```bash
curl -s -X PUT "http://localhost:8080/api/v1/projects/$PROJECT_ID/env-vars" \
  -H 'Content-Type: application/json' \
  -d '{
    "vars": [
      {"key": "DEMO_USER", "value": "demo", "secret": false},
      {"key": "DEMO_PASSWORD", "value": "correct-horse-battery-staple", "secret": true}
    ]
  }'
```

Then redeploy so the new variables reach the container.

### Option B: nginx basic auth on the HyBrick proxy

Serve the project through the HyBrick reverse proxy and protect the hostname with
nginx's `auth_basic`. Create a password file on the host and reference it from the
generated route or from a hand-written server block in `deploy/nginx/conf.d/`:

```bash
sudo apt-get install -y apache2-utils
sudo htpasswd -c /etc/nginx/.demo-auth demo
sudo chmod 640 /etc/nginx/.demo-auth
```

```nginx
server {
    listen 80;
    server_name demo.example.com;

    auth_basic "HyBrick demo";
    auth_basic_user_file /etc/nginx/.demo-auth;

    location / {
        proxy_pass http://127.0.0.1:31000;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_buffering off;
        proxy_read_timeout 3600s;
    }
}
```

Mount that file into the nginx container and reload:

```bash
docker compose -f deploy/docker-compose.yml exec nginx nginx -t
docker compose -f deploy/docker-compose.yml exec nginx nginx -s reload
```

### Option C: a third-party access proxy

Services such as Cloudflare Access, Tailscale Funnel, ngrok, or a VPN layer can sit
in front of the app and enforce identity. These are outside HyBrick but are the right
choice if the demo needs to be private.

---

## Troubleshooting

### `cloudflared` not found

Symptoms: the tunnel request fails immediately, and the error mentions the binary or
`ENOENT`.

```bash
which cloudflared
cloudflared --version
```

Fixes:

- Install the binary on the **Docker host** (see [Prerequisites](#prerequisites)).
- Set `HYBRICK_TUNNEL_BINARY` to its absolute path, for example
  `HYBRICK_TUNNEL_BINARY=/usr/local/bin/cloudflared`.
- If the control plane runs in a container, the binary must exist **inside the
  control-plane container** or be mounted into it. The Docker host's `PATH` is not
  shared with the container.

```bash
docker compose -f deploy/docker-compose.yml exec control-plane which cloudflared
```

### Quick tunnel quota or rate limit

Symptoms: `cloudflared` exits with a message about the number of tunnels, a quota, or
a rate limit.

- Quick tunnels are rate-limited per source IP. Wait a few minutes and retry.
- Close tunnels you no longer need; each active tunnel holds a Cloudflare edge
  connection.
- Check `GET /api/v1/tunnels` for tunnels that HyBrick believes are closed but whose
  `cloudflared` process is still alive, and kill the leftover process:

  ```bash
  pkill -f 'cloudflared tunnel' || true
  ```

- Cloudflare occasionally limits quick tunnels for shared or datacenter IP ranges. If
  it persists, use a named tunnel with your own domain instead of a quick tunnel.

### Port conflict

Symptoms: the tunnel request fails with a bind error, or the public URL returns a
502.

- The tunnel forwards to the port the app container publishes on the host. If two
  containers publish the same host port, the second one fails to start; check the
  container ports before opening a tunnel.
- A conflict between the app port and the control plane's port (8080) or nginx (80)
  also breaks the tunnel: the public URL would hit the wrong service.
- Verify the target directly before blaming the tunnel:

  ```bash
  curl -s -I http://127.0.0.1:31000
  ```

  If that fails, the problem is the container, not the tunnel.

### Container not ready

Symptoms: the tunnel request fails with "container not ready" or "no running
deployment".

- Wait for the deployment to reach `RUNNING`:

  ```bash
  curl -s "http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID"
  ```

- A container can be `RUNNING` while the app inside it is still booting. Add a
  readiness delay, or poll the app's own port until it answers before opening the
  tunnel:

  ```bash
  until curl -sf http://127.0.0.1:31000/ >/dev/null; do sleep 1; done
  ```

### Tunnel opens but the URL returns 502 or 503

- The edge reached the host but the app did not answer. Check that the app listens on
  `0.0.0.0` inside the container, not on `127.0.0.1`.
- Check the container logs through the SSE stream:

  ```bash
  curl -N "http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID/logs"
  ```

- Check the `cloudflared` process output in the control-plane logs for the upstream
  address it resolved.

### Concurrency limit reached

Symptoms: the tunnel request is rejected with a conflict error mentioning the maximum
number of active tunnels.

- List and stop the tunnels you no longer need:

  ```bash
  curl -s http://localhost:8080/api/v1/tunnels
  curl -s -X DELETE http://localhost:8080/api/v1/tunnels/$TUNNEL_ID
  ```

- Or raise `HYBRICK_TUNNEL_MAX_ACTIVE` and restart the control plane.

### Tunnel disappears after a control-plane restart

Quick tunnels are tied to the `cloudflared` process, which is a child of the control
plane. Restarting the control plane terminates the tunnels; recreate them afterwards.
Keep the TTL short so stale links do not linger.
