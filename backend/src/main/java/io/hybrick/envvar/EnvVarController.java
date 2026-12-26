package io.hybrick.envvar;

import io.hybrick.project.Project;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST controller for project environment variables.
 *
 * <p>PUT replaces the full set of variables for a project. Secret values are encrypted before
 * storage; GET returns masked values for secrets so plaintext is never leaked through the API. The
 * id path variable is accepted as a string so that malformed UUIDs surface as HTTP 404 rather than
 * a 400 type-mismatch error.
 */
@RestController
@RequestMapping("/api/v1/projects")
public class EnvVarController {

    private final io.hybrick.project.ProjectRepository projects;
    private final EnvVarRepository envVars;
    private final SecretCipher cipher;

    public EnvVarController(io.hybrick.project.ProjectRepository projects,
                            EnvVarRepository envVars, SecretCipher cipher) {
        this.projects = projects;
        this.envVars = envVars;
        this.cipher = cipher;
    }

    /**
     * Replaces all environment variables for a project.
     *
     * @param request each entry carries key, value and secret flag
     * @return the stored variables (secrets masked)
     * @throws ResponseStatusException HTTP 404 when the project does not exist
     */
    @PutMapping("/{id}/env-vars")
    @Transactional
    public List<EnvVarResponse> put(@PathVariable String id,
                                    @Valid @RequestBody List<Map<String, Object>> request) {
        Project project = projects.findById(parseUuid(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Project not found: " + id));

        envVars.deleteByProject(project);

        List<EnvVariable> stored = request.stream()
                .map(entry -> toVariable(project, entry))
                .collect(Collectors.toList());
        envVars.saveAll(stored);

        return stored.stream().map(this::toResponse).collect(Collectors.toList());
    }

    /**
     * Returns all environment variables for a project. Secret values are masked.
     *
     * @throws ResponseStatusException HTTP 404 when the project does not exist
     */
    @GetMapping("/{id}/env-vars")
    @Transactional(readOnly = true)
    public List<EnvVarResponse> get(@PathVariable String id) {
        UUID uuid = parseUuid(id);
        if (!projects.existsById(uuid)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + id);
        }
        return envVars.findByProjectOrderByVarKey(projects.getReferenceById(uuid)).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    private UUID parseUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + id);
        }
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
