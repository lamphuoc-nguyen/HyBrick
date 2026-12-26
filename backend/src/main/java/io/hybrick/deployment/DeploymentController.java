package io.hybrick.deployment;

import io.hybrick.project.Project;
import io.hybrick.project.ProjectRepository;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST controller for deployments.
 *
 * <p>Creating a deployment records a {@code QUEUED} deployment row for a project; the deployment
 * worker (not yet implemented) picks it up and drives it through the build/run lifecycle. Getting
 * a deployment returns its current status and any recorded image/container details.
 */
@RestController
@RequestMapping("/api/v1/deployments")
public class DeploymentController {

    private final ProjectRepository projects;
    private final DeploymentRepository deployments;

    public DeploymentController(ProjectRepository projects, DeploymentRepository deployments) {
        this.projects = projects;
        this.deployments = deployments;
    }

    /**
     * Creates a new queued deployment for a project.
     *
     * @param request the request body; may carry {@code versionTag}. Defaults to a timestamp-based
     *                tag when absent.
     * @return the created deployment with HTTP 201
     * @throws ResponseStatusException HTTP 404 when the project does not exist
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public DeploymentResponse create(@PathVariable String id,
                                     @Valid @RequestBody DeploymentCreateRequest request) {
        Project project = projects.findById(parseUuid(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Project not found: " + id));

        String versionTag = request.versionTag() != null && !request.versionTag().isBlank()
                ? request.versionTag()
                : "deploy-" + Instant.now().toEpochMilli();

        Deployment deployment = new Deployment(project, versionTag);
        return new DeploymentResponse(deployments.save(deployment));
    }

    /**
     * Returns the deployment with the given id.
     *
     * @throws ResponseStatusException HTTP 404 when no deployment has that id
     */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public DeploymentResponse get(@PathVariable String id) {
        return deployments.findById(parseUuid(id))
                .map(DeploymentResponse::new)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Deployment not found: " + id));
    }

    private UUID parseUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Deployment not found: " + id);
        }
    }

    /**
     * Request body for creating a deployment.
     */
    public record DeploymentCreateRequest(String versionTag) {
    }
}
