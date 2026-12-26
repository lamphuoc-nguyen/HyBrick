# Progress Log

## Session: 2026-12-26 (continue HyBrick work)

- Explored repo: only `HyBrickApplication.java` existed in main source; tests existed for project, envvar, deployment, detector, proxy packages + `ApiIntegrationTest`.
- Implemented all missing source classes (20 files):
  - `io.hybrick.common.ApiException`, `ProblemDetailAdvice`
  - `io.hybrick.project.ProjectLanguage`, `Project` (entity), `ProjectRepository`, `ProjectResponse`, `ProjectController`
  - `io.hybrick.envvar.SecretCipher`, `SecretCipherConfiguration`, `EnvVariable`, `EnvVarRepository`, `EnvVarResponse`, `EnvVarController`
  - `io.hybrick.deployment.DeploymentState`, `DeploymentStateMachine`
  - `io.hybrick.detector.LanguageDetector`, `DockerfileGenerator`
  - `io.hybrick.proxy.NginxConfigRenderer`
  - `io.hybrick.tunnel.TunnelController`
- Fixed: missing UUID imports, LanguageDetector try-catch on non-throwing calls, `SecretCipher` not registered as Spring bean, `MethodArgumentTypeMismatchException` → 404 for non-UUID path vars, default cpuCores/memoryLimitMb on project create, `@Modifying` on delete query.
- `.\\mvnw.cmd verify`: `BUILD SUCCESS`, all 46 tests pass (41 unit + 5 integration), jar packaged.
