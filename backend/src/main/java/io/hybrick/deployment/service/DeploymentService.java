package io.hybrick.deployment.service;

import io.hybrick.deployment.config.DeploymentResponse;
import java.util.List;
import java.util.UUID;

/**
 * Business logic for deployment lifecycle: create and read deployments.
 *
 * <p>Service layer sits between the REST controller and the JPA repository/log store.
 */
public interface DeploymentService {

    /**
     * Creates a new queued deployment for a project.
     *
     * @param projectId the project to deploy
     * @param versionTag optional version tag; defaults to a timestamp-based tag
     * @return the created deployment response
     */
    DeploymentResponse create(UUID projectId, String versionTag);

    /**
     * Returns the deployment with the given id.
     */
    DeploymentResponse get(UUID id);

    /**
     * Returns all deployments for a project, most recent first.
     *
     * @param projectId the project
     * @return list of deployment responses, may be empty
     */
    List<DeploymentResponse> listByProject(UUID projectId);
}
