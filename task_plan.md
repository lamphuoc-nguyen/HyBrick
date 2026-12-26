# Task Plan: Implement HyBrick source classes so all tests pass

## Goal

Implement all missing domain classes, entities, repositories, and REST controllers referenced by the existing test suite in `backend/src/test`, so that `.\\mvnw.cmd verify` passes from `backend/` (no Docker, no network).

## Next Step

Write the plan (this file), then implement Phase 1 classes (`ApiException`, `ProjectLanguage`).

## Current Phase

Phase 1

## Phases

### Phase 1: Common foundation & project language

- [x] Create `io.hybrick.common.ApiException`
- [x] Create `io.hybrick.project.ProjectLanguage` enum (fromSlug, defaultPort, values: NODE, PYTHON, GO, JAVA, RUBY, PHP, RUST, STATIC, UNKNOWN)
- **Status:** complete

### Phase 2: Project domain (entity, repository, controller, ProjectResponse)
- [x] Create `Project` JPA entity
- [x] Create `ProjectRepository` (Spring Data JPA)
- [x] Create `ProjectResponse` record
- [x] Create `ProjectController` with POST/GET/PATCH/DELETE `/api/v1/projects`
- **Status:** complete

### Phase 3: EnvVar domain (SecretCipher, entity, repository, controller, EnvVarResponse)
- [x] Create `SecretCipher` (AES-256-GCM, masterKeyFromBase64, encrypt/decrypt)
- [x] Create `EnvVariable` JPA entity
- [x] Create `EnvVarRepository`
- [x] Create `EnvVarResponse` record
- [x] Create `EnvVarController` with PUT/GET `/api/v1/projects/{id}/env-vars`
- **Status:** complete

### Phase 4: Remaining pure-logic classes
- [x] Create `DeploymentState` enum + `DeploymentStateMachine` (canTransition/requireTransition)
- [x] Create `LanguageDetector` (detect/detectMarkers)
- [x] Create `DockerfileGenerator` (generate per language)
- [x] Create `NginxConfigRenderer` (render)
- **Status:** complete

### Phase 5: Problem-detail handler + tunnel endpoint
- [x] Create RFC 9457-style `@RestControllerAdvice` problem responses (404 with correlationId)
- [x] Create `TunnelController` GET `/api/v1/tunnels` returning `{enabled: false}` when disabled
- **Status:** complete

### Phase 6: Full build verification
- [x] Run `.\\mvnw.cmd test` from `backend/` — all 46 tests pass
- [x] Run `.\\mvnw.cmd verify` from `backend/` — full build, `BUILD SUCCESS`, jar packaged
- **Status:** complete

### Phase 7: Documentation sync (docs match implemented behaviour)
- [x] architecture.md — implementation status callout; API exposure note on project data model
- [x] polyglot-guide.md — detector marker precedence/default ports match implementation; Dockerfiles minimal in this version
- [x] tunnel-demo.md — tunnel creation marked as target design, not yet implemented
- **Status:** complete

## Key Questions

1. Does Flyway run the PostgreSQL-specific V1 migration against H2 in tests? If yes, entities may need `@Table` + dialect tuning or migration must be skipped for H2.
2. What JSON shape does the integration test expect for project create/response (fields: name, slug, sourcePath, cpuCores, memoryLimitMb)?

## Decisions Made

| Decision | Rationale |
|----------|-----------|
| Implement to make existing tests pass first | Tests define the API contract; no new endpoints beyond what tests need |
| Use constructor injection, Javadoc on public types | Per AGENTS.md code conventions |
| H2 in-memory for tests (already in test properties) | Tests must not require a shared database |

## Errors Encountered

| Error | Attempt | Resolution |
|-------|---------|------------|

## Notes

- AGENTS.md forbids modifying `db/migration/*.sql`, `application.yml` production defaults, `.env` files, CI workflows, Docker socket touches.
- Tests must not require Docker daemon, network, or shared DB — keep all logic unit-testable and hermetic.