package io.hybrick.deployment.service;

import io.hybrick.deployment.Deployment;
import io.hybrick.deployment.DeploymentLogStore;
import io.hybrick.deployment.DeploymentRepository;
import io.hybrick.deployment.DeploymentResponse;
import io.hybrick.project.Project;
import io.hybrick.project.ProjectRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link DeploymentService}.
 *
 * <p>Owns deployment creation rules: default version tag, initial log entry, and status
 * initialization to {@code QUEUED}.
 */
@Service
@Transactional
public class DeploymentServiceImpl implements DeploymentService {

    private final ProjectRepository projects;
    private final DeploymentRepository deployments;
    private final DeploymentLogStore logStore;

    /**
     * Creates the service.
     *
     * @param projects   project repository
     * @param deployments deployment repository
     * @param logStore   in-memory deployment log store
     */
    public DeploymentServiceImpl(ProjectRepository projects,
                                 DeploymentRepository deployments,
                                 DeploymentLogStore logStore) {
        this.projects = projects;
        this.deployments = deployments;
        this.logStore = logStore;
    }

    @Override
    public DeploymentResponse create(UUID projectId, String versionTag) {
        Project project = projects.findById(projectId)
                .orElseThrow(() -> new io.hybrick.common.ApiException(
                        "Project not found: " + projectId, HttpStatus.NOT_FOUND));

        if (versionTag == null || versionTag.isBlank()) {
            versionTag = "deploy-" + Instant.now().toEpochMilli();
        }

        Deployment deployment = new Deployment(project, versionTag);
        Deployment saved = deployments.save(deployment);
        logStore.append(saved.getId(), "Deployment queued (version " + versionTag + ")");
        return new DeploymentResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public DeploymentResponse get(UUID id) {
        return deployments.findById(id)
                .map(DeploymentResponse::new)
                .orElseThrow(() -> new io.hybrick.common.ApiException(
                        "Deployment not found: " + id, HttpStatus.NOT_FOUND));
    }
}
