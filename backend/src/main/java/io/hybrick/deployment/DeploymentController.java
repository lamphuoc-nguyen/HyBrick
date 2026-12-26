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
 *
 * <p>Endpoints:
 * <ul>
 *   <li>{@code POST /api/v1/projects/{projectId}/deployments} — create a queued deployment</li>
 *   <li>{@code GET /api/v1/deployments/{id}} — get a deployment by id</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1")
public class DeploymentController {

    private final ProjectRepository projects;
    private final DeploymentRepository deployments;
    private final DeploymentLogStore logStore;

    public DeploymentController(ProjectRepository projects,
                                DeploymentRepository deployments,
                                DeploymentLogStore logStore) {
        this.projects = projects;
        this.deployments = deployments;
        this.logStore = logStore;
    }

    /**
     * Creates a new queued deployment for a project.
     *
     * @param projectId the project to deploy
     * @param request   the request body; may carry {@code versionTag}. Defaults to a timestamp-based
     *                  tag when absent.
     * @return the created deployment with HTTP 201
     * @throws ResponseStatusException HTTP 404 when the project does not exist
     */
    @PostMapping("/projects/{projectId}/deployments")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public DeploymentResponse create(@PathVariable String projectId,
                                     @Valid @RequestBody DeploymentCreateRequest request) {
        UUID uuid = parseUuid(projectId, "Project not found: ");
        Project project = projects.findById(uuid)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Project not found: " + projectId));

        String versionTag = request.versionTag() != null && !request.versionTag().isBlank()
                ? request.versionTag()
                : "deploy-" + Instant.now().toEpochMilli();

        Deployment deployment = new Deployment(project, versionTag);
        Deployment saved = deployments.save(deployment);
        logStore.append(saved.getId(), "Deployment queued (version " + versionTag + ")");
        return new DeploymentResponse(saved);
    }

    /**
     * Returns the deployment with the given id.
     *
     * @throws ResponseStatusException HTTP 404 when no deployment has that id
     */
    @GetMapping("/deployments/{id}")
    @Transactional(readOnly = true)
    public DeploymentResponse get(@PathVariable String id) {
        UUID uuid = parseUuid(id, "Deployment not found: ");
        return deployments.findById(uuid)
                .map(DeploymentResponse::new)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Deployment not found: " + id));
    }

    private UUID parseUuid(String id, String notFoundMessage) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, notFoundMessage + id);
        }
    }

    /**
     * Request body for creating a deployment.
     */
    public record DeploymentCreateRequest(String versionTag) {
    }
}
