package io.hybrick.deployment.service.impl;

import io.hybrick.deployment.config.DeploymentResponse;
import io.hybrick.deployment.entity.Deployment;
import io.hybrick.deployment.config.DeploymentLogStore;
import io.hybrick.deployment.repository.DeploymentRepository;
import io.hybrick.deployment.service.DeploymentService;
import io.hybrick.project.entity.Project;
import io.hybrick.project.repository.ProjectRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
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
     * @param deployments deployments repository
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
                .orElseThrow(() -> new io.hybrick.common.config.ApiException(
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
                .orElseThrow(() -> new io.hybrick.common.config.ApiException(
                        "Deployment not found: " + id, HttpStatus.NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeploymentResponse> listByProject(UUID projectId) {
        Project project = projects.findById(projectId)
                .orElseThrow(() -> new io.hybrick.common.config.ApiException(
                        "Project not found: " + projectId, HttpStatus.NOT_FOUND));
        return deployments.findByProjectOrderByCreatedAtDesc(project).stream()
                .map(DeploymentResponse::new)
                .collect(Collectors.toList());
    }
}
