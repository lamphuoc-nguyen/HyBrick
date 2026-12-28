# Contributing to HyBrick

Thanks for your interest in improving HyBrick. This document explains how to get a change
through the door.

## Before you start

- **Search existing issues.** A bug or feature may already be tracked.
- **Open an issue first for anything substantial.** A short design discussion up front saves
  everyone time. Small fixes can go straight to a pull request.
- **Security reports do not belong in the public issue tracker.** See [SECURITY.md](SECURITY.md).

## Development setup

HyBrick is a single Maven module under `backend/`. You need JDK 21 and a running Docker Engine
for the deployment paths; the unit and API tests do not need Docker.

```sh
git clone https://github.com/your-org/hybrick.git
cd hybrick
cd backend
./mvnw test
```

The Maven wrapper pins the build tool version, so always use `./mvnw` (or `mvnw.cmd` on Windows)
rather than a locally installed Maven.

### Running the control plane locally

```sh
cd backend
export HYBRICK_MASTER_KEY=$(openssl rand -base64 32)
export HYBRICK_DOCKER_ENABLED=true
./mvnw spring-boot:run
```

The API is then available on `http://localhost:8080` and the health endpoint on
`http://localhost:8080/actuator/health`.

On Windows PowerShell the equivalent is:

```powershell
$env:HYBRICK_MASTER_KEY = [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
./mvnw.cmd spring-boot:run
```

## Code conventions

The project follows standard Java conventions as used by the Spring Boot community:

- Four-space indentation, no tabs, UTF-8, LF line endings.
- Lines are at most 120 characters wide.
- `final` on local variables and parameters is not required; immutability is preferred where it
  does not complicate the code.
- Every public type and method carries Javadoc explaining *why* it exists, not just what it does.
- Package names are lowercase and reflect the bounded context (`io.hybrick.deployment`,
  `io.hybrick.envvar`, and so on).
- Prefer constructor injection over field injection. Do not use `@Autowired` on fields.
- Do not add a dependency without explaining the trade-off in the pull request.

### Commit messages

Use the Conventional Commits format:

```
feat(deployment): add a rollback endpoint
fix(envvar): mask secret values in error messages
docs(polyglot): document the PHP recipe
chore(deps): bump Spring Boot to 3.5.16
```

The scope is the affected package or area. Keep the subject line in the imperative mood and
under 72 characters.

## Pull requests

1. Create a branch from `main`: `git checkout -b feature/my-change`.
2. Make your change, including tests.
3. Run the build: `cd backend && ./mvnw verify`.
4. Push and open a pull request describing:
   - What problem the change solves.
   - How it was tested.
   - Any operational impact (new configuration, migrations, breaking API changes).
5. Link the related issue.

CI runs the Maven build on every pull request and must be green before a review starts.

## Tests

- Unit tests live next to the class they cover in `src/test/java`, named `*Test`.
- Integration tests that boot the Spring context are named `*IntegrationTest`.
- Every new public method should have at least one test. Bug fixes must come with a regression
  test that fails without the fix.
- Tests must not depend on a running Docker daemon, on the network, or on a shared database.
  The integration test uses an in-memory H2 database for exactly this reason.

## Documentation

Documentation lives in `docs/`. If you change behaviour that a user can observe, update the
matching document in the same pull request:

| Change | Document |
| --- | --- |
| API endpoints, data model, lifecycle | `docs/architecture.md` |
| Language detection or generated Dockerfiles | `docs/polyglot-guide.md` |
| Tunnel behaviour, TTL, guard | `docs/tunnel-demo.md` |
| Configuration or environment variables | `deploy/.env.example` |

## Reporting bugs

Open an issue with:

- What you did, what you expected, and what happened instead.
- HyBrick version, JDK version, Docker version, and operating system.
- The relevant portion of the control plane log, with secrets removed.
- The `X-Request-Id` correlation id if the problem produced an error response.

## Code of conduct

Be respectful and constructive. Assume good faith, critique code rather than people, and accept
that maintainers may ask for changes before merging. Harassment or exclusionary behaviour is not
tolerated in any project space.

## License

By contributing you agree that your contributions are licensed under the
[Apache License 2.0](LICENSE).
