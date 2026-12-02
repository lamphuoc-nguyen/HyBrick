package io.hybrick.envvar;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/env-vars")
public class EnvVarController {

    private final EnvVarService envVarService;

    public EnvVarController(EnvVarService envVarService) {
        this.envVarService = envVarService;
    }

    @PutMapping
    public List<EnvVarResponse> replaceAll(@PathVariable String projectId,
                                            @Valid @RequestBody List<EnvVarRequest> requests) {
        return envVarService.replaceAll(projectId, requests);
    }

    @GetMapping
    public List<EnvVarResponse> list(@PathVariable String projectId) {
        return envVarService.list(projectId);
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@PathVariable String projectId) {
        envVarService.deleteAll(projectId);
        return ResponseEntity.noContent().build();
    }
}
