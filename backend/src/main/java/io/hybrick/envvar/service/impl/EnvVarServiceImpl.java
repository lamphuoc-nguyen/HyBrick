package io.hybrick.envvar.service.impl;

import io.hybrick.common.config.ApiException;
import io.hybrick.envvar.config.EnvVarResponse;
import io.hybrick.envvar.config.SecretCipher;
import io.hybrick.envvar.entity.EnvVariable;
import io.hybrick.envvar.repository.EnvVarRepository;
import io.hybrick.envvar.service.EnvVarService;
import io.hybrick.project.entity.Project;
import io.hybrick.project.repository.ProjectRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link EnvVarService}.
 *
 * <p>Encrypts secret values with AES-256-GCM before persisting, and masks secret values on read so
 * plaintext secrets never leave the control plane.
 */
@Service
@Transactional
public class EnvVarServiceImpl implements EnvVarService {

    private final ProjectRepository projects;
    private final EnvVarRepository envVars;
    private final SecretCipher cipher;

    /**
     * Creates the service.
     *
     * @param projects project repository
     * @param envVars  environment variable repository
     * @param cipher   secret cipher for AES-256-GCM encryption
     */
    public EnvVarServiceImpl(ProjectRepository projects,
                             EnvVarRepository envVars, SecretCipher cipher) {
        this.projects = projects;
        this.envVars = envVars;
        this.cipher = cipher;
    }

    @Override
    public List<EnvVarResponse> put(UUID projectId, List<Map<String, Object>> request) {
        Project project = projects.findById(projectId)
                .orElseThrow(() -> new ApiException("Project not found: " + projectId,
                        HttpStatus.NOT_FOUND));

        envVars.deleteByProject(project);

        List<EnvVariable> stored = request.stream()
                .map(entry -> toVariable(project, entry))
                .collect(Collectors.toList());
        envVars.saveAll(stored);

        return stored.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<EnvVarResponse> get(UUID projectId) {
        if (!projects.existsById(projectId)) {
            throw new ApiException("Project not found: " + projectId,
                    HttpStatus.NOT_FOUND);
        }
        Project project = projects.getReferenceById(projectId);
        return envVars.findByProjectOrderByVarKey(project).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    private EnvVariable toVariable(Project project, Map<String, Object> entry) {
        String key = String.valueOf(entry.getOrDefault("key", ""));
        String value = String.valueOf(entry.getOrDefault("value", ""));
        boolean secret = Boolean.TRUE.equals(entry.get("secret"));
        String encrypted = secret ? cipher.encrypt(value) : value;
        return new EnvVariable(project, key, encrypted, secret);
    }

    private EnvVarResponse toResponse(EnvVariable variable) {
        if (variable.isSecret()) {
            return new EnvVarResponse(variable.getVarKey(), "********", true, true);
        }
        return new EnvVarResponse(variable.getVarKey(), variable.getVarValueEnc(), false, false);
    }
}
