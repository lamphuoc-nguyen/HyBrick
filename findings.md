# Findings

## Test-to-class mapping (classes referenced by tests, none exist yet in main)

- `io.hybrick.common.ApiException` (used by DeploymentStateMachineTest, ProjectLanguageTest, SecretCipherTest)
- `io.hybrick.project.ProjectLanguage` (enum: fromSlug, defaultPort; values NODE/PYTHON/GO/JAVA/RUBY/PHP/RUST/STATIC/UNKNOWN)
- `io.hybrick.project.ProjectResponse` (record; fields id, name, slug, cpuCores, memoryLimitMb used by ApiIntegrationTest)
- `io.hybrick.envvar.SecretCipher` (encrypt/decrypt, masterKeyFromBase64 rejecting non-32-byte keys)
- `io.hybrick.envvar.EnvVarResponse` (record; key, value, secret, masked fields)
- `io.hybrick.deployment.DeploymentStateMachine` (canTransition, requireTransition)
- `io.hybrick.deployment.DeploymentState` (enum: PENDING/QUEUED/BUILDING/DEPLOYING/RUNNING/STOPPED/FAILED; isTerminal)
- `io.hybrick.detector.LanguageDetector` (detect, detectMarkers)
- `io.hybrick.detector.DockerfileGenerator` (generate(language, port) -> String)
- `io.hybrick.proxy.NginxConfigRenderer` (render(routes, nameMapper, upstreamHost) -> String)

## API contract from ApiIntegrationTest

- POST `/api/v1/projects` -> 201 ProjectResponse (body: name, slug, sourcePath, cpuCores, memoryLimitMb); duplicate slug -> 409
- GET `/api/v1/projects/{id}` -> 200 ProjectResponse
- PATCH `/api/v1/projects/{id}` with JSON body (e.g. {"name": "Renamed"}) -> 200
- DELETE `/api/v1/projects/{id}` -> 204
- GET `/api/v1/projects/does-not-exist` -> 404 with `{"status": 404, "correlationId": ...}` (RFC 9457 problem)
- PUT `/api/v1/projects/{id}/env-vars` with [{key, value, secret}] -> 200 list
- GET `/api/v1/projects/{id}/env-vars` -> list of {key, value, secret, masked}; secret values masked as "********", plaintext not leaked
- GET `/api/v1/tunnels` -> 200 {"enabled": false} when tunnel disabled

## Constraints

- AGENTS.md: constructor injection only; Javadoc on public types; 4-space indent; LF; max 120 cols; tests must not need Docker/network/shared DB.
- Forbidden: db/migration/*.sql, application.yml production defaults, .env files, CI workflows, Docker socket touches.
- Migration V1 uses PostgreSQL-specific `gen_random_uuid()` / `TIMESTAMPTZ`; default DB is H2. Tests set `ddl-auto=create-drop` + H2 in-memory, so Hibernate schema generation likely bypasses Flyway for tests — but verify Flyway doesn't fail on H2.
