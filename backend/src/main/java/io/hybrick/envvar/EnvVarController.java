package io.hybrick.envvar;

import io.hybrick.envvar.service.EnvVarService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * <p>The controller is thin: it parses path variables, delegates business logic to
 * {@link EnvVarService}, and translates service exceptions into HTTP responses.
 *
 * <p>PUT replaces the full set of variables for a project. Secret values are encrypted before
 * storage; GET returns masked values for secrets so plaintext is never leaked through the API.
 */
@RestController
@RequestMapping("/api/v1/projects")
public class EnvVarController {

    private final EnvVarService envVarService;

    public EnvVarController(EnvVarService envVarService) {
        this.envVarService = envVarService;
    }

    /**
     * Replaces all environment variables for a project.
     *
     * @param request each entry carries key, value and secret flag
     * @return the stored variables (secrets masked)
     */
    @PutMapping("/{id}/env-vars")
    public List<EnvVarResponse> put(@PathVariable String id,
                                    @Valid @RequestBody List<Map<String, Object>> request) {
        return envVarService.put(parseUuid(id), request);
    }

    /**
     * Returns all environment variables for a project. Secret values are masked.
     */
    @GetMapping("/{id}/env-vars")
    public List<EnvVarResponse> get(@PathVariable String id) {
        return envVarService.get(parseUuid(id));
    }

    private UUID parseUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + id);
        }
    }
}
