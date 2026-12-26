# AGENTS.md

Instructions for AI agents working in this repository.

## Tech stack

- **Language:** Java 21
- **Framework:** Spring Boot 3.5.16 (Maven, single module under `backend/`)
- **Persistence:** Spring Data JPA, H2 (file-backed, default) or PostgreSQL, Flyway migrations in
  `backend/src/main/resources/db/migration/`
- **Docker integration:** `docker-java-core` 3.7.1 (unix socket transport) — the control plane
  talks to the host Docker Engine directly
- **API:** REST under `/api/v1`, RFC 9457-style problem details, SSE for container logs
- **Self-hosting:** Docker Compose in `deploy/` (PostgreSQL + backend + nginx)

## Project layout

```
hybrick/
├── backend/                     Spring Boot control plane + worker + SSE
│   ├── pom.xml                  single Maven module, wrapper pins the toolchain
│   ├── Dockerfile
│   └── src/main/
│       ├── java/io/hybrick/     packages: project, envvar, deployment, detector,
│       │                        docker, proxy, tunnel, cleanup
│       └── resources/
│           ├── application.yml  all settings, env-var overridable
│           └── db/migration/    Flyway SQL
├── deploy/                      Docker Compose self-hosting kit, nginx, setup script
├── docs/                        architecture.md, polyglot-guide.md, tunnel-demo.md
└── .github/workflows/           CI: mvn verify, shellcheck, Docker image, release
```

## Verification commands

Run from `backend/` with the Maven wrapper (never a locally installed Maven):

```powershell
cd backend
.\mvnw.cmd test      # unit + API integration tests, no Docker or network needed
.\mvnw.cmd verify    # full build, this is what CI runs
```

Shell script lint (CI runs this on Linux):

```sh
shellcheck deploy/scripts/setup.sh
```

There is no dedicated `lint` or `typecheck` task — `verify` covers compile, tests, and packaging.

## Code conventions

- Four-space indent, no tabs, UTF-8, LF line endings, max 120 columns (`.editorconfig` +
  `CONTRIBUTING.md`). YAML/XML/JSON use two-space indent, `*.sh` uses two-space indent.
- Constructor injection only; never `@Autowired` on fields.
- Every public type and method carries Javadoc explaining **why** it exists.
- Package names lowercase, mirroring the bounded context (`io.hybrick.deployment`,
  `io.hybrick.envvar`, ...).
- Prefer immutability when it does not complicate the code; `final` on locals is optional.
- No new dependency without explaining the trade-off.
- Tests live next to the class in `src/test/java`, named `*Test`; Spring context tests are named
  `*IntegrationTest`.
- Every new public method needs at least one test. Bug fixes need a regression test that fails
  without the fix.
- Tests must not require a running Docker daemon, the network, or a shared database.

## Documentation coupling

If you change user-observable behaviour, update the matching document in the same change:

| Change | Document |
| --- | --- |
| API endpoints, data model, deployment lifecycle | `docs/architecture.md` |
| Language detection or generated Dockerfiles | `docs/polyglot-guide.md` |
| Tunnel behaviour, TTL, guard settings | `docs/tunnel-demo.md` |
| New or renamed environment variables | `deploy/.env.example` |

## Forbidden zones

Do not modify these without explicit permission from the maintainer:

- `backend/src/main/resources/db/migration/*.sql` — migrations that have already been applied.
- `deploy/.env`, `deploy/.env.example` secrets, or any real `.env` file.
- `backend/src/main/resources/application.yml` production-affecting defaults
  (e.g. `hybrick.docker.enabled`, `hybrick.tunnel.enabled`, datasource URL).
- `SECURITY.md` and the threat-model sections of `docs/architecture.md`.
- CI workflow definitions in `.github/workflows/`.
- Anything that touches the host Docker socket, the nginx config directory, or the master key.

Never commit or echo `HYBRICK_MASTER_KEY`; it is a Base64 32-byte key that encrypts all stored
secrets and cannot be recovered if lost.

## Security reminders

- The control plane holds the Docker socket, so anyone who can reach the API can run privileged
  containers on the host. Keep the API on a trusted network.
- External commands (`docker`, `nginx`, `cloudflared`) are invoked with fixed argument vectors,
  never through a shell.
- Proxy reload/validate commands are operator-configured strings; treat them as trusted input.

## Workflow

- Work in Plan mode first for anything non-trivial: explore, then propose, then build.
- Run `.\mvnw.cmd verify` from `backend/` before considering a change done.
- Use the `review` subagent before committing or opening a pull request.
- Use the `debug` subagent to isolate a failing test or runtime error before changing code.
- Commit messages follow Conventional Commits (`feat(deployment): ...`, `fix(envvar): ...`),
  imperative mood, subject under 72 characters.
