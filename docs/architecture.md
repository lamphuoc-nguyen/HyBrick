# HyBrick Architecture

HyBrick is a self-hosted, single-host local PaaS. A Spring Boot control plane accepts
project definitions over a REST API, builds them into Docker images, runs them in
isolated containers, publishes them through an nginx reverse proxy, and can expose a
running container to the public internet through a short-lived Cloudflare quick tunnel.

Everything HyBrick manages lives on the same Docker host as the control plane. There is
no separate scheduler, no cluster agent, and no external build service.

> **Current implementation status** — this document describes the full target design. The endpoints and behaviour below that are implemented in the current version: `POST/GET/PATCH/DELETE /api/v1/projects`, `PUT/GET /api/v1/projects/{id}/env-vars` (secret values AES-256-GCM encrypted and masked on read), and `GET /api/v1/tunnels` (reports `enabled: false` when tunnelling is disabled). Deployment creation (`POST /api/v1/projects/{id}/deployments`), log streaming (`GET /api/v1/deployments/{id}/logs`), and tunnel creation (`POST /api/v1/projects/{id}/tunnel`) are part of the target design and are not yet implemented. The worker, Docker, proxy-write, and tunnel packages described in the component diagram are likewise not yet built.

---

## 1. Component diagram

```mermaid
graph TD
    subgraph clients[Clients]
        UI[API client / curl / CLI]
        BROWSER[Browser]
    end

    subgraph edge[Edge]
        NGINX[nginx<br/>:80 / :443<br/>reverse proxy]
    end

    subgraph control[HyBrick control plane (Spring Boot 3.5, Java 21)]
        API[REST API /api/v1]
        PROJ[project<br/>CRUD]
        ENV[envvar<br/>AES-256-GCM]
        DET[detector<br/>language + Dockerfile]
        DEP[deployment<br/>state machine]
        WORKER[deployment worker thread]
        DOCKER[docker<br/>docker-java client]
        PROXY[proxy<br/>nginx config writer]
        TUNNEL[tunnel<br/>cloudflared]
    end

    subgraph state[State]
        DB[(PostgreSQL 5432)]
        SOCK[Docker Engine<br/>/var/run/docker.sock]
        CACHE[(build cache volume)]
    end

    subgraph runtime[Runtime]
        APP[app containers<br/>one per deployment]
        CF[cloudflared process]
    end

    UI -->|HTTP :8080 direct, or :80 via nginx| API
    BROWSER -->|:80 / :443| NGINX
    NGINX -->|proxy_pass to upstream| APP
    API --> PROJ
    API --> ENV
    API --> DEP
    API --> TUNNEL
    PROJ --> DB
    ENV --> DB
    DEP --> DB
    WORKER -->|polls QUEUED| DEP
    WORKER --> DOCKER
    DOCKER --> SOCK
    SOCK --> APP
    WORKER --> DET
    DET --> PROJ
    WORKER --> PROXY
    PROXY -->|writes vhost + nginx -t + reload| NGINX
    WORKER --> CACHE
    TUNNEL --> CF
    CF -->|public URL| APP
```

### ASCII fallback

```text
        clients (curl / browser)
                 |
          +------+------+
          |             |
     nginx :80/:443   control-plane :8080
          |             |
          |        +----+-----+-----------+-------------+
          |        | project  envvar     deployment     tunnel
          |        |    |        |           |
          |        |    +----+----+           | worker thread
          |        |          |                v
          |        |       PostgreSQL      docker-java
          |        |       :5432                |
          |        |                       /var/run/docker.sock
          |        |                            |
          |        |                     app containers
          |        |                            |
          |        +--> proxy (writes nginx.conf, validates, reloads)
          |        +--> tunnel (cloudflared quick tunnel) --> public URL
          +--------------------------------------------------> app traffic
```

---

## 2. Control plane and worker split

HyBrick runs as a single Spring Boot process with two logical halves.

**Control-plane half (request threads).** Handles all HTTP traffic under `/api/v1`:
project CRUD, environment variables, deployment creation, tunnel management, and log
streaming. Request threads are short-lived and stateless; every mutation is persisted
to PostgreSQL before the request returns, so a control-plane restart never loses the
definition of a project or a deployment.

**Worker half (deployment worker thread).** A background worker polls the database for
deployments in the `QUEUED` state, claims one, and drives it through the state machine:
detect language, build the Docker image, create and start the container, register the
upstream route with the proxy package, and mark the deployment `RUNNING`. Because the
worker is in the same JVM, the control plane can answer "what is the state of my
deployment" while the build is still running, and it can stream logs over SSE as they
arrive.

Why one process instead of two:

- The Docker socket is the only privileged integration point; there is just one place
  to audit it.
- There is no message broker to operate for a single-host deployment.
- State transitions are transactional against the same database the API reads.

The trade-off is that the control plane cannot be scaled horizontally without a
distributed lock on the deployment queue. HyBrick is deliberately single-host; the
database row lock that claims a queued deployment is the only concurrency control.

---

## 3. Deployment state machine

```mermaid
stateDiagram-v2
    [*] --> PENDING: POST /projects/{id}/deployments
    PENDING --> QUEUED: worker picks up the record
    QUEUED --> BUILDING: image build started
    BUILDING --> DEPLOYING: image built, container created
    DEPLOYING --> RUNNING: container started, proxy route registered
    RUNNING --> STOPPED: POST /deployments/{id}/stop
    BUILDING --> FAILED: build error or timeout
    DEPLOYING --> FAILED: container start error
    RUNNING --> FAILED: container exits or health check fails
    STOPPED --> [*]
    FAILED --> [*]
```

Semantics:

| State | Meaning | What the worker is doing |
| --- | --- | --- |
| `PENDING` | The deployment record exists but has not been claimed. | Nothing yet. |
| `QUEUED` | The record is eligible for pickup. | Waiting on the worker's poll loop. |
| `BUILDING` | A Docker image is being produced from the project source. | `docker-java` build call, streaming build output into the deployment log buffer. |
| `DEPLOYING` | The image exists; the container is being created and started. | Container create + start, resource limits and env vars applied. |
| `RUNNING` | The container is up and the proxy route is live. | Idle; logs are streamed on demand. |
| `STOPPED` | A deliberate stop was requested and the container was removed. | Idle. |
| `FAILED` | The deployment failed. The failure reason is recorded on the deployment. | Idle; cleanup of any partial container/image. |

Only `RUNNING` deployments serve traffic. A failed or stopped deployment leaves no
route behind in nginx.

---

## 4. Request lifecycle

The canonical flow for shipping a new app:

1. **Create the project.** `POST /api/v1/projects` records the name, slug, language,
   internal container port, CPU/memory limits, and the source path on the Docker host.
   The slug becomes the hostname used by the proxy (`<slug>.<base-domain>`).
2. **Set environment variables.** `PUT /api/v1/projects/{id}/env-vars` replaces the
   variable set for the project. Entries marked `secret: true` are encrypted with
   AES-256-GCM before they touch the database. `GET` returns the variables with secret
   values masked.
3. **Enqueue a deployment.** `POST /api/v1/projects/{id}/deployments` creates a
   deployment row in the `QUEUED` state, which the worker picks up on its next poll.
4. **Detect and build.** The detector inspects the source path for known marker files
   and chooses a Dockerfile template and default port. The worker builds the image
   using the shared build-cache volume, then creates the container with the project's
   port, CPU limit, memory limit, and decrypted environment variables.
5. **Run.** The container starts and the deployment becomes `RUNNING`. Container logs
   are readable over `GET /api/v1/deployments/{id}/logs` as Server-Sent Events.
6. **Publish the route.** The proxy package writes a per-project nginx server block
   pointing at the container's published port, validates the whole configuration with
   `nginx -t`, and reloads nginx only if validation succeeds.
7. **Optionally open a tunnel.** `POST /api/v1/projects/{id}/tunnel` starts cloudflared
   and returns a public URL such as `https://random-words.trycloudflare.com` that
   forwards to the container's port. The tunnel expires on its own after the configured
   TTL, and at most `HYBRICK_TUNNEL_MAX_ACTIVE` tunnels may be open at once.

### Sequence view

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API
    participant W as Worker
    participant D as Docker Engine
    participant N as nginx
    participant T as cloudflared

    C->>A: POST /projects
    C->>A: PUT /projects/{id}/env-vars
    C->>A: POST /projects/{id}/deployments
    A-->>C: 201 {id, state: QUEUED}
    W->>W: claim QUEUED deployment
    W->>W: detect language + render Dockerfile
    W->>D: build image (cache volume)
    W->>D: create + start container
    W->>N: write vhost, nginx -t, reload
    W->>A: status = RUNNING
    C->>A: GET /deployments/{id}/logs (SSE)
    A->>D: stream container logs
    C->>A: POST /projects/{id}/tunnel
    A->>T: start quick tunnel
    A-->>C: {publicUrl, expiresAt}
```

---

## 5. Data model

The exact column names are owned by the JPA entities; this is the logical model.

**project**

| Field | Type | Notes |
| --- | --- | --- |
| `id` | UUID string | Primary key. |
| `name` | string | Human-readable name. |
| `slug` | string, unique | DNS-safe identifier used for hostnames and container naming. |
| `language` | enum/string | `node`, `python`, `go`, `java`, `ruby`, `php`, `rust`, `static`, `unknown`. |
| `port` | int | Port the process listens on *inside* the container. |
| `cpuCores` | decimal | CPU ceiling in fractional cores. Passed to the container's CPU quota. |
| `memoryLimitMb` | long | Memory ceiling in mebibytes. Passed to the container memory limit. |
| `sourcePath` | string | Absolute path on the Docker host where the source lives. |
| `dockerfilePath` | string | Optional path to a custom Dockerfile relative to `sourcePath`. |
| `createdAt` / `updatedAt` | timestamp | Bookkeeping. |

> **API exposure note** — the database schema (`V1__init_schema.sql`) also defines `detected_stack` (language) and `container_port` on `projects`, but the project entity and API in this version expose only `id`, `name`, `slug`, `sourcePath`, `cpuCores`, and `memoryLimitMb`. Language detection and port assignment are planned for the deployment worker, not yet surfaced on the project record.

**env_var**

| Field | Type | Notes |
| --- | --- | --- |
| `id` | UUID string | Primary key. |
| `projectId` | FK | Owning project. |
| `key` | string | Variable name. |
| `value` | string | Plaintext, or the base64 envelope of IV + ciphertext + auth tag when `secret`. |
| `secret` | boolean | When true, the API masks the value on read. |

Secret rows store the ciphertext, the 12-byte GCM nonce, and the authentication tag
alongside the value; decryption uses the master key.

**deployment**

| Field | Type | Notes |
| --- | --- | --- |
| `id` | UUID string | Primary key. |
| `projectId` | FK | Target project. |
| `state` | enum | `PENDING`, `QUEUED`, `BUILDING`, `DEPLOYING`, `RUNNING`, `STOPPED`, `FAILED`. |
| `imageTag` | string | Image produced for this deployment. |
| `containerId` | string | Docker container identifier while running. |
| `containerName` | string | Container name derived from the project slug. |
| `hostPort` | int | Host port the container is published on. |
| `errorMessage` | string | Populated on `FAILED`. |
| `createdAt` / `updatedAt` | timestamp | Bookkeeping. |
| `startedAt` / `stoppedAt` | timestamp | Set when the container starts and when the deployment reaches a terminal state. |

**tunnel**

| Field | Type | Notes |
| --- | --- | --- |
| `id` | UUID string | Primary key. |
| `projectId` / `deploymentId` | FK | What the tunnel points at. |
| `localUrl` | string | The local target that cloudflared forwards to. |
| `publicUrl` | string | `https://*.trycloudflare.com` URL. |
| `expiresAt` | timestamp | Derived from the TTL at creation time. |
| `status` | enum/string | `STARTING`, `ACTIVE`, `CLOSED`, `EXPIRED`, `FAILED`. |

The worker also keeps short-lived in-memory state for build log buffers; that state is
not durable and is discarded on restart.

---

## 6. Docker Engine interaction

HyBrick talks to the Docker Engine through the Unix socket mounted at
`/var/run/docker.sock`, using the `docker-java` client (core + zerodep transport).
`HYBRICK_DOCKER_SOCKET` selects the endpoint and defaults to
`unix:///var/run/docker.sock`.

Operations performed by the `docker` package:

| Operation | Purpose | Notes |
| --- | --- | --- |
| Build image | Turn project source into a runnable image | Uses the generated Dockerfile and the shared build-cache volume so repeated builds are fast. |
| Create container | Instantiate the app | Applies the container name derived from the project slug, the internal port, CPU/memory limits, and the decrypted environment variables. |
| Start container | Move the deployment to `RUNNING` | Startup failures move the deployment to `FAILED` with the engine's error message. |
| Stop / remove container | Clean up on stop or failure | Removes the container so the port and name are released. |
| Stream logs | Feed `GET /api/v1/deployments/{id}/logs` | Uses the engine's log stream with `follow` and `stdout`/`stderr` multiplexing. |
| Remove image | Auto-clean after cleanup | HyBrick removes images and build temp directories that are no longer referenced by a live deployment. |
| Remove cache | Auto-clean | Unreferenced build cache layers and temp directories are pruned on a schedule. |

The socket is the only privileged surface. See
[Security model](#7-security-model) for the trust boundary it creates.

---

## 7. Proxy reload safety mechanism

The `proxy` package owns the nginx configuration directory
(`HYBRICK_PROXY_CONFIG_DIR`, e.g. `/etc/nginx/conf.d` inside the nginx container and
the same path inside the control-plane container so both see the same shared volume).

Adding a route is a four-step, failure-safe sequence:

1. **Render.** Build the server block for the project: server name derived from the
   slug and `HYBRICK_PUBLIC_BASE_DOMAIN`, the upstream host and published port, proxy
   headers, and the SSE-safe proxy settings (`proxy_http_version 1.1`,
   `proxy_buffering off`, `proxy_read_timeout 3600s`, `X-Accel-Buffering no`).
2. **Atomic write.** Write the new file to a temporary name in the same directory,
   `fsync`, then `rename` it over the target. `rename` within a filesystem is atomic,
   so nginx never observes a half-written file.
3. **Validate.** Run `nginx -t` (`HYBRICK_PROXY_RELOAD_CMD` is the reload command; the
   validation step is always performed first). If validation fails, the error output is
   captured and the previous configuration is restored by renaming the saved copy back
   over the broken file, then re-validating.
4. **Reload.** Only after a successful validation does HyBrick run
   `HYBRICK_PROXY_RELOAD_CMD` to send the reload signal to nginx. The command runs in
   the nginx container's context, reached through the Docker Engine API (the control
   plane uses docker-java to execute it inside the nginx container), so `nginx` must
   be on that container's `PATH`. A failed reload leaves the old workers serving
   traffic with the old configuration.

For the reload to see the same files the control plane just wrote, both containers
mount the same configuration directory at the same path. In the packaged stack that is
`deploy/nginx/conf.d`, mounted at `/etc/nginx/conf.d` in both containers.

Consequences:

- A malformed generated vhost can never take nginx down. The previous configuration
  stays live and the deployment is marked `FAILED`.
- Removing a route follows the same path in reverse: delete the file atomically,
  validate, then reload. If validation fails, the file is restored and the route stays.
- nginx keeps serving existing connections during a reload; old workers finish their
  in-flight requests.

---

## 8. Tunnel TTL and concurrency guard

The `tunnel` package drives `cloudflared` in quick-tunnel mode
(`cloudflared tunnel --url http://<host>:<port>`). It captures the assigned public URL
from the process output.

**TTL.** Every tunnel is created with an expiry timestamp of
`now + HYBRICK_TUNNEL_TTL_MINUTES` (default: 60 minutes). A scheduled sweeper stops
tunnels whose `expiresAt` has passed and marks them `EXPIRED`. Stopping a tunnel
terminates the cloudflared process and removes the mapping.

**Concurrency guard.** At most `HYBRICK_TUNNEL_MAX_ACTIVE` tunnels (default: 3) may be
`ACTIVE` at any moment. The guard is checked under a lock when the tunnel is created,
so concurrent requests cannot exceed the limit; a request over the limit is rejected
with a conflict response rather than silently queued.

**Feature flag.** `HYBRICK_TUNNEL_ENABLED=false` disables the tunnel endpoints
entirely, including the creation attempt, so a host without the `cloudflared` binary
can run HyBrick without exposing anything publicly.

A tunnel points at the container's published port on the Docker host, not at nginx. If
the host also serves the project through nginx, use the nginx route for the stable
hostname and the tunnel for the shareable demo link.

---

## 9. Security model

### Secrets at rest

- Environment variables marked secret are encrypted with **AES-256-GCM** before they
  are persisted.
- The master key is supplied through the `HYBRICK_MASTER_KEY` environment variable and
  must be 32 bytes encoded as base64. Generate one with `openssl rand -base64 32`.
- The master key is never written to disk by HyBrick, never logged, and never returned
  by the API. Losing it makes existing secret values unreadable.
- The GCM nonce and authentication tag are stored alongside the ciphertext. A
  tampered ciphertext fails the authentication check and surfaces as an error rather
  than as garbage plaintext.
- Rotating the master key requires re-encrypting every secret row; there is no
  built-in rotation command in this version.

### Secrets over the API

- `GET /api/v1/projects/{id}/env-vars` returns secret values masked (for example
  `********`). Plaintext secret values are never echoed back.
- Secret values are decrypted only when a container is being created, and are then
  visible to anyone who can inspect the container (`docker inspect`), to the Docker
  daemon, and to the process inside the container. Treat container access as
  equivalent to secret access.

### Docker socket trust boundary

Mounting `/var/run/docker.sock` into the control-plane container grants **root-equivalent
access to the host**. Anyone who can reach the control-plane API can, indirectly,
escalate to the host if the API exposes an arbitrary-image or arbitrary-command path.

Mitigations in this design:

- The API never accepts an arbitrary Dockerfile, arbitrary host path, or arbitrary
  shell command from a client. Dockerfiles are rendered from templates chosen by the
  detector, and source paths must exist under the configured source root.
- The control plane's port should not be exposed directly to an untrusted network.
  Put nginx (and ideally authentication) in front of it.
- Run the stack on a host whose workloads you are willing to lose.

### Other boundaries

- The control plane has no built-in user authentication. If you expose it beyond a
  trusted LAN, put an authenticating reverse proxy in front of it.
- The public tunnel endpoints are unauthenticated by design and are meant for demos.
- Request correlation IDs are attached to every request and every log line, which
  makes tracing a call through the worker and the Docker layer straightforward, but
  correlation IDs are not an authorization mechanism.
- Errors are returned as JSON problem responses with the correlation ID included.

---

## 10. Configuration reference

All configuration is supplied as environment variables. In the packaged stack they
come from `deploy/.env`, which Docker Compose loads with `env_file: .env`.

| Variable | Required | Default | Purpose |
| --- | --- | --- | --- |
| `HYBRICK_MASTER_KEY` | yes | none | Base64-encoded 32-byte key for AES-256-GCM encryption of secret environment variables. Generate with `openssl rand -base64 32`. |
| `SPRING_DATASOURCE_URL` | no (production) | none | JDBC URL for PostgreSQL, e.g. `jdbc:postgresql://postgres:5432/hybrick`. |
| `SPRING_DATASOURCE_USERNAME` | no (production) | none | Database user. |
| `SPRING_DATASOURCE_PASSWORD` | no (production) | none | Database password. |
| `HYBRICK_DOCKER_SOCKET` | no | `unix:///var/run/docker.sock` | Docker Engine endpoint used by docker-java. |
| `HYBRICK_PROXY_ENABLED` | no | `true` | Enables the proxy package (route registration and nginx reloads). |
| `HYBRICK_PROXY_CONFIG_DIR` | no | `/etc/nginx/conf.d` | Directory holding the generated nginx server blocks. Must be the same path in the control plane and nginx containers when they share a volume. |
| `HYBRICK_PROXY_RELOAD_CMD` | no | `nginx -t && nginx -s reload` | Command used to validate and reload the nginx configuration. It runs in the nginx container's context (for example through a Docker exec), so `nginx` must be on that container's `PATH`. |
| `HYBRICK_TUNNEL_ENABLED` | no | `false` | Enables public quick tunnels. Requires the `cloudflared` binary. |
| `HYBRICK_TUNNEL_BINARY` | no | `cloudflared` | Path or name of the `cloudflared` binary. |
| `HYBRICK_TUNNEL_TTL_MINUTES` | no | `60` | Lifetime of a tunnel before it is expired automatically. |
| `HYBRICK_TUNNEL_MAX_ACTIVE` | no | `3` | Maximum number of concurrently active tunnels. |
| `HYBRICK_PUBLIC_BASE_DOMAIN` | no | `localhost` | Base domain used to build project hostnames, e.g. `apps.example.com` produces `my-app.apps.example.com`. |

Optional convenience variable used by the packaged stack only:

| Variable | Default | Purpose |
| --- | --- | --- |
| `TZ` | `UTC` | Container timezone for the control plane, PostgreSQL, and nginx. |

Spring Boot's own configuration properties (`server.port`, `spring.jpa.*`,
`management.endpoints.*`) remain available as `SPRING_*`/`SERVER_*` environment
variables, but the table above is the HyBrick-specific surface.

---

## 11. Local development versus production

### Local development

Goal: fast iteration, no external dependencies, easy restarts.

```bash
# backend, from the repo root
cd backend
./mvnw spring-boot:run
```

- The control plane listens on `http://localhost:8080`.
- `SPRING_DATASOURCE_URL` may point at an embedded H2 database (the H2 driver is on the
  runtime classpath), so PostgreSQL is optional for a quick start.
- `HYBRICK_PROXY_ENABLED=false` if nginx is not running on the host.
- `HYBRICK_TUNNEL_ENABLED=false` unless you are actively testing tunnels.
- On Windows or macOS, Docker Desktop provides the socket at a different path; point
  `HYBRICK_DOCKER_SOCKET` at the platform endpoint (for example
  `unix:///Users/<user>/.docker/run/docker.sock` on macOS). Verify it with
  `docker context inspect` before starting.
- Source paths are host paths. The control plane passes them to the Docker daemon, so
  on a non-Linux host the daemon resolves them against the daemon's filesystem, not
  yours. Use a path that exists in the daemon's context.

### Production-ish single host

Goal: durable state, automatic restarts, a stable hostname, and a narrow public
surface. This is what `deploy/docker-compose.yml` provides.

- PostgreSQL 16 with a named volume for durable state; the control plane waits for the
  database to become healthy before starting.
- The control plane runs from a built image and is restarted unless it stops.
- nginx terminates client traffic on 80/443 and proxies to the control plane and to
  project containers.
- The Docker socket is mounted read-only where the daemon permits it, but the control
  plane still needs it to create containers.
- `HYBRICK_MASTER_KEY` comes from `deploy/.env` and must be backed up: it is the only
  way to read back encrypted secrets.
- TLS certificates live in `deploy/nginx/certs`.
- Put authentication in front of nginx if the host is reachable from an untrusted
  network.

### Comparison

| Concern | Local development | Production-ish stack |
| --- | --- | --- |
| Database | H2 in-memory or file | PostgreSQL 16, named volume |
| Entrypoint | `mvnw spring-boot:run` | `deploy/scripts/setup.sh` then `docker compose up -d` |
| Process supervision | none | Docker Compose restart policies |
| Proxy | disabled or host nginx | nginx container, validated reloads |
| Public exposure | none | optional quick tunnels, TTL-bounded |
| Configuration | shell environment | `deploy/.env` |
| Data durability | none | named volumes (`postgres-data`, `nginx-conf`, `build-cache`) |
