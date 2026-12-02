package io.hybrick.envvar;

import io.hybrick.common.ApiException;
import io.hybrick.project.ProjectService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EnvVarService {

    private static final Logger log = LoggerFactory.getLogger(EnvVarService.class);

    private final EnvVarRepository envVarRepository;
    private final ProjectService projectService;
    private final SecretCipher secretCipher;

    public EnvVarService(EnvVarRepository envVarRepository, ProjectService projectService,
                         SecretCipher secretCipher) {
        this.envVarRepository = envVarRepository;
        this.projectService = projectService;
        this.secretCipher = secretCipher;
    }

    /**
     * Replaces the full set of environment variables for a project.
     *
     * <p>The operation is a bulk replace rather than a merge so that removing a variable from the
     * request body actually removes it from the deployment.
     *
     * @param projectId project that owns the variables
     * @param requests  desired end state
     * @return the stored variables, with secret values masked
     */
    @Transactional
    public List<EnvVarResponse> replaceAll(String projectId, List<EnvVarRequest> requests) {
        projectService.require(projectId);

        Map<String, EnvVarRequest> desired = new LinkedHashMap<>();
        for (EnvVarRequest request : requests) {
            if (desired.putIfAbsent(request.key(), request) != null) {
                throw ApiException.badRequest("Duplicate environment variable key '" + request.key() + "'");
            }
        }

        List<EnvVar> existing = envVarRepository.findAllByProjectIdOrderByKeyAsc(projectId);
        Map<String, EnvVar> existingByKey = new LinkedHashMap<>();
        for (EnvVar envVar : existing) {
            existingByKey.put(envVar.getKey(), envVar);
        }

        List<EnvVar> saved = new ArrayList<>();
        for (EnvVarRequest request : desired.values()) {
            EnvVar envVar = existingByKey.get(request.key());
            String storedValue = request.secret()
                    ? secretCipher.encrypt(request.value() == null ? "" : request.value())
                    : request.value() == null ? "" : request.value();

            if (envVar == null) {
                envVar = new EnvVar(projectId, request.key(), storedValue, request.secret());
            } else {
                envVar.setValue(storedValue);
                envVar.setSecret(request.secret());
            }
            saved.add(envVar);
        }

        for (EnvVar envVar : existing) {
            if (!desired.containsKey(envVar.getKey())) {
                envVarRepository.delete(envVar);
            }
        }

        List<EnvVar> persisted = envVarRepository.saveAll(saved);
        log.info("Replaced {} environment variable(s) for project {}", persisted.size(), projectId);
        return persisted.stream().map(EnvVarResponse::masked).toList();
    }

    @Transactional(readOnly = true)
    public List<EnvVarResponse> list(String projectId) {
        projectService.require(projectId);
        return envVarRepository.findAllByProjectIdOrderByKeyAsc(projectId).stream()
                .map(EnvVarResponse::masked)
                .toList();
    }

    /**
     * Resolves the variables for a deployment.
     *
     * <p>Unlike the API-facing list, this returns decrypted values because the container runtime
     * needs the real values. Callers must not log the result.
     *
     * @param projectId project whose variables to resolve
     * @return key/value pairs ready to pass to the container runtime
     */
    @Transactional(readOnly = true)
    public Map<String, String> resolveForDeployment(String projectId) {
        Map<String, String> resolved = new LinkedHashMap<>();
        for (EnvVar envVar : envVarRepository.findAllByProjectIdOrderByKeyAsc(projectId)) {
            resolved.put(envVar.getKey(), envVar.isSecret() ? secretCipher.decrypt(envVar.getValue())
                    : envVar.getValue());
        }
        return resolved;
    }

    @Transactional
    public void deleteAll(String projectId) {
        projectService.require(projectId);
        envVarRepository.deleteAllByProjectId(projectId);
    }
}
