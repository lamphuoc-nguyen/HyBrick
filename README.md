# HyBrick

A self-hosted local PaaS that runs polyglot apps in isolated Docker containers, exposes public
tunnels for instant MVP demos, and auto-cleans images, cache, and build temp.

HyBrick gives you the three things a local PaaS needs and nothing else: a declarative API for
managing applications, a worker that builds and runs them for real, and a way to hand someone a
public link without owning a domain or a CI pipeline.

```
POST /api/v1/projects          create an app, language auto-detected
PUT  /api/v1/projects/:id/env-vars   set configuration, secrets encrypted
POST /api/v1/projects/:id/deployments   queue a build and run
POST /api/v1/projects/:id/tunnel   get a public https link, with a TTL
```

## What it does

- **Polyglot by default.** HyBrick inspects your source tree, recognises Node, Python, Go, Java,
  Ruby, PHP, Rust, and static sites, and generates a starter Dockerfile for it. Bring your own
  Dockerfile whenever you want to.
- **Real isolation.** Every deployment runs in its own container with a CPU ceiling, a memory
  ceiling, and an isolated environment. No shared runtime, no global state.
- **Secrets stay secret.** Environment variables marked as secret are encrypted at rest with
  AES-256-GCM and are masked in every API response.
- **One-command deployment.** The worker builds the image, starts the container, publishes a
  host port, and wires up the reverse proxy.
- **Live logs over SSE.** Container logs stream to the browser through a Server-Sent Events
  endpoint, not a polling loop.
- **A public link when you need one.** A cloudflared quick tunnel gives you an `https://` URL in
  seconds, guarded by a time-to-live and a concurrency cap.
- **Cleans up after itself.** Dangling images and the build cache are pruned on a schedule.

## Quick start

### Run the control plane

You need JDK 21 and a Docker Engine.

```sh
git clone https://github.com/your-org/hybrick.git
cd hybrick/backend

export HYBRICK_MASTER_KEY=$(openssl rand -base64 32)
./mvnw spring-boot:run
```

The API is on `http://localhost:8080`, and health is on `http://localhost:8080/actuator/health`.

On Windows PowerShell:

```powershell
cd hybrick\backend
$env:HYBRICK_MASTER_KEY = [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
.\mvnw.cmd spring-boot:run
```

### Deploy an application

```sh
# 1. Create a project. The language is detected from the files in sourcePath.
curl -X POST http://localhost:8080/api/v1/projects \
  -H 'Content-Type: application/json' \
  -d '{"name":"Hello","slug":"hello","sourcePath":"/srv/hello"}'

# 2. Set configuration. Secrets are encrypted at rest and masked in responses.
curl -X PUT http://localhost:8080/api/v1/projects/PROJECT_ID/env-vars \
  -H 'Content-Type: application/json' \
  -d '[{"key":"LOG_LEVEL","value":"info","secret":false},
       {"key":"API_TOKEN","value":"s3cr3t","secret":true}]'

# 3. Deploy.
curl -X POST http://localhost:8080/api/v1/projects/PROJECT_ID/deployments

# 4. Watch the logs.
curl -N http://localhost:8080/api/v1/deployments/DEPLOYMENT_ID/logs
```

### Run the full stack with Docker Compose

```sh
cd deploy
cp .env.example .env
./scripts/setup.sh
```

That brings up PostgreSQL, the control plane, and nginx, waits for the health check to pass, and
prints the URL to use. See [`deploy/README.md`](deploy/README.md) for the details.

## Documentation

| Document | Contents |
| --- | --- |
| [`docs/architecture.md`](docs/architecture.md) | Components, deployment state machine, data model, security model |
| [`docs/polyglot-guide.md`](docs/polyglot-guide.md) | Deploying Node, Python, Go, Java, Ruby, PHP, Rust, and static sites |
| [`docs/tunnel-demo.md`](docs/tunnel-demo.md) | Opening a public demo link, TTL and guards, troubleshooting |
| [`deploy/README.md`](deploy/README.md) | Operating the Docker Compose stack |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | Development setup, conventions, pull request process |
| [`SECURITY.md`](SECURITY.md) | Threat model, reporting a vulnerability, hardening checklist |

## Architecture at a glance

```
                    ┌──────────────────────────────────────┐
   HTTP / SSE  ───▶ │  Control Plane (Spring Boot, :8080)  │
                    │                                      │
                    │  project ── envvar ── deployment      │
                    │      │         │           │          │
                    │      │         │      ┌────▼─────┐    │
                    │      │         │      │  Worker  │    │
                    │      ▼         ▼      └────┬─────┘    │
                    │   ┌─────────┐ ┌────────┐    │          │
                    │   │ detector│ │ proxy  │    │          │
                    │   └─────────┘ └────────┘    │          │
                    └─────────────────────────────┼──────────┘
                                                  │
                    ┌─────────────────────────────▼──────────┐
                    │  Docker Engine (/var/run/docker.sock)  │
                    │  build image ── start container ── logs │
                    └─────────────────────────────┬──────────┘
                                                  │
                    ┌─────────────────────────────▼──────────┐
                    │  nginx (:80/:443)  ◀── config + reload  │
                    └────────────────────────────────────────┘
```

The control plane, the worker, and the log stream share one runtime but are separate concerns.
The worker owns every Docker interaction, so a long build never blocks an API request. The
reverse proxy is only ever touched through a validate-then-reload sequence that rolls back on
failure.

## API overview

All endpoints live under `/api/v1` and return JSON. Errors use an RFC 9457 style problem
document with a `correlationId` that also appears in the server log.

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/projects` | Create a project |
| `GET` | `/api/v1/projects` | List projects |
| `GET` | `/api/v1/projects/{id}` | Read a project |
| `PATCH` | `/api/v1/projects/{id}` | Update a project |
| `DELETE` | `/api/v1/projects/{id}` | Delete a project |
| `PUT` | `/api/v1/projects/{id}/env-vars` | Replace the environment variable set |
| `GET` | `/api/v1/projects/{id}/env-vars` | List environment variables, secrets masked |
| `DELETE` | `/api/v1/projects/{id}/env-vars` | Clear all environment variables |
| `POST` | `/api/v1/projects/{id}/deployments` | Queue a deployment |
| `GET` | `/api/v1/projects/{id}/deployments` | List deployments for a project |
| `GET` | `/api/v1/deployments/{id}` | Read a deployment |
| `POST` | `/api/v1/deployments/{id}/stop` | Stop a deployment |
| `GET` | `/api/v1/deployments/{id}/logs` | Stream container logs (SSE) |
| `POST` | `/api/v1/projects/{id}/tunnel` | Open a public tunnel |
| `GET` | `/api/v1/tunnels` | List tunnels and guard settings |
| `DELETE` | `/api/v1/tunnels/{id}` | Close a tunnel |
| `GET` | `/api/v1/proxy/routes` | Show the current proxy routing table |
| `POST` | `/api/v1/proxy/reload` | Force a proxy configuration reload |
| `POST` | `/api/v1/detect` | Detect a language and preview a Dockerfile |
| `GET` | `/actuator/health` | Health check |

### Deployment lifecycle

```
PENDING ──▶ QUEUED ──▶ BUILDING ──▶ DEPLOYING ──▶ RUNNING
                │           │            │            │
                └───────────┴────────────┴────────────┴──▶ FAILED
                                                RUNNING ──▶ STOPPED
```

`FAILED` and `STOPPED` are terminal. Illegal transitions are rejected with a `409`.

## Configuration

Every setting has a sensible default and an environment variable override.

| Variable | Default | Purpose |
| --- | --- | --- |
| `HYBRICK_MASTER_KEY` | *(required)* | Base64 encoded 32-byte key for AES-256-GCM |
| `SPRING_DATASOURCE_URL` | file-backed H2 | Database URL |
| `SPRING_DATASOURCE_USERNAME` | `sa` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | *(empty)* | Database password |
| `HYBRICK_DOCKER_SOCKET` | `/var/run/docker.sock` | Docker Engine socket |
| `HYBRICK_DOCKER_ENABLED` | `true` | Enable the Docker integration |
| `HYBRICK_DOCKER_NETWORK` | `bridge` | Network for created containers |
| `HYBRICK_IMAGE_PREFIX` | `hybrick` | Prefix for built image tags |
| `HYBRICK_PROXY_ENABLED` | `false` | Manage the nginx configuration |
| `HYBRICK_PROXY_CONFIG_DIR` | `/etc/nginx/conf.d` | Where the config is written |
| `HYBRICK_PROXY_RELOAD_CMD` | `nginx -s reload` | Command used to reload nginx |
| `HYBRICK_PUBLIC_BASE_DOMAIN` | `localhost` | Base domain for generated hostnames |
| `HYBRICK_TUNNEL_ENABLED` | `false` | Enable public tunnels |
| `HYBRICK_TUNNEL_BINARY` | `cloudflared` | Path to the cloudflared binary |
| `HYBRICK_TUNNEL_TTL_MINUTES` | `60` | Tunnel lifetime |
| `HYBRICK_TUNNEL_MAX_ACTIVE` | `3` | Concurrent tunnel limit |
| `HYBRICK_WORKER_THREADS` | `2` | Parallel deployment workers |
| `HYBRICK_HOST_PORT_RANGE_START` | `20000` | First host port in the publish range |
| `HYBRICK_HOST_PORT_RANGE_END` | `20999` | Last host port in the publish range |

The full list with comments lives in [`deploy/.env.example`](deploy/.env.example).

## Security posture

Read [`SECURITY.md`](SECURITY.md) before exposing HyBrick to anything but your own machine. The
short version:

- The control plane holds the Docker socket, which means it can run privileged containers on the
  host. Anyone who can reach the API can do that too. Keep the API on a trusted network.
- `HYBRICK_MASTER_KEY` encrypts your secrets. Lose it and the secrets are gone for good. Never
  commit it.
- Tunnels publish to the open internet with no authentication. Use them for demos.
- There is no built-in user authentication yet. Put a reverse proxy with basic auth in front of
  the API if you need it.

## Development

```sh
cd backend
./mvnw test          # unit and API integration tests
./mvnw verify        # full build
```

The tests do not need Docker or a network. The integration test runs against an in-memory H2
database.

## Project layout

```
hybrick/
├── .github/workflows/
│   └── ci-release.yml           Test, build the Docker image, publish a GitHub Release on v* tags
├── backend/                     Spring Boot modular monolith (control plane + worker + SSE)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/io/hybrick/
│       │   ├── project/         Apps, ports, resource limits
│       │   ├── envvar/          Environment variables and AES-256 secrets
│       │   ├── deployment/      State machine, async worker, SSE logs
│       │   ├── detector/        Stack/port/.env.example detection, Dockerfile generation
│       │   ├── docker/          Docker Engine client (host /var/run/docker.sock)
│       │   ├── proxy/           Internal reverse proxy (optional)
│       │   ├── tunnel/          Public tunnels with TTL and guards
│       │   └── cleanup/         Temp builds, dangling images, build cache, reconciliation
│       └── resources/
│           ├── application.yml  Reads configuration from .env
│           └── db/migration/    Flyway SQL migrations (PostgreSQL)
├── deploy/                      One-command self-hosting kit
│   ├── docker-compose.yml       postgres + backend (mounts the host Docker socket)
│   ├── .env.example
│   └── scripts/setup.sh
├── docs/                        Community documentation
├── .gitattributes               Forces LF for *.sh and Dockerfile* on Windows checkouts
├── .gitignore
├── LICENSE                      Apache License 2.0
├── CONTRIBUTING.md
├── SECURITY.md
└── README.md
```

## Roadmap

- User authentication and per-project access control.
- Rolling updates: start the new container, then swap the proxy route.
- A minimal web UI over the API.
- Persistent volumes and scheduled backups.
- Bring-your-own cloud provider for tunnels.

## License

Apache License 2.0. See [`LICENSE`](LICENSE).
