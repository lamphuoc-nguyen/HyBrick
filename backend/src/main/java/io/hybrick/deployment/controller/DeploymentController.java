package io.hybrick.deployment.controller;

import io.hybrick.deployment.config.DeploymentResponse;
import io.hybrick.deployment.service.DeploymentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
 * <p>The controller is thin: it parses path variables, delegates business logic to
 * {@link DeploymentService}, and translates service exceptions into HTTP responses.
 *
 * <p>Endpoints:
 * <ul>
 *   <li>{@code POST /api/v1/projects/{projectId}/deployments} — create a queued deployment</li>
 *   <li>{@code GET /api/v1/projects/{projectId}/deployments} — list deployments for a project</li>
 *   <li>{@code GET /api/v1/deployments/{id}} — get a deployment by id</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1")
public class DeploymentController {

    private final DeploymentService deploymentService;

    public DeploymentController(DeploymentService deploymentService) {
        this.deploymentService = deploymentService;
    }

    /**
     * Creates a new queued deployment for a project.
     *
     * @param projectId the project to deploy
     * @param request   the request body; may carry {@code versionTag}. Defaults to a timestamp-based
     *                  tag when absent.
     * @return the created deployment with HTTP 201
     */
    @PostMapping("/projects/{projectId}/deployments")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public DeploymentResponse create(@PathVariable String projectId,
                                     @Valid @RequestBody DeploymentCreateRequest request) {
        String versionTag = request.versionTag() != null && !request.versionTag().isBlank()
                ? request.versionTag()
                : null;
        return deploymentService.create(parseUuid(projectId), versionTag);
    }

    /**
     * Returns all deployments for a project, most recent first.
     *
     * @param projectId the project
     * @return list of deployment responses, may be empty
     */
    @GetMapping("/projects/{projectId}/deployments")
    public List<DeploymentResponse> listByProject(@PathVariable String projectId) {
        return deploymentService.listByProject(parseUuid(projectId));
    }

    /**
     * Returns the deployment with the given id.
     */
    @GetMapping("/deployments/{id}")
    public DeploymentResponse get(@PathVariable String id) {
        return deploymentService.get(parseUuid(id));
    }

    private UUID parseUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found: " + id);
        }
    }

    /**
     * Request body for creating a deployment.
     */
    public record DeploymentCreateRequest(String versionTag) {
    }
}
