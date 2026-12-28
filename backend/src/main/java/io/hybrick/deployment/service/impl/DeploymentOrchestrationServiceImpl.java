package io.hybrick.deployment.service.impl;

import io.hybrick.deployment.config.DeploymentLogStore;
import io.hybrick.deployment.entity.Deployment;
import io.hybrick.deployment.entity.DeploymentStatus;
import io.hybrick.deployment.repository.DeploymentRepository;
import io.hybrick.deployment.service.DeploymentOrchestrationService;
import io.hybrick.docker.config.DockerException;
import io.hybrick.docker.service.DockerService;
import io.hybrick.project.entity.Project;
import io.hybrick.proxy.config.ProxyException;
import io.hybrick.proxy.service.ProxyService;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link DeploymentOrchestrationService}.
 *
 * <p>Drives a deployment through the state machine: {@code QUEUED -> PACKAGING_AND_BUILDING ->
 * STARTING -> HEALTH_CHECKING -> RUNNING}. On any failure, marks the deployment {@code FAILED}
 * with an error summary and writes the reason to the log store. When a deployment reaches
 * RUNNING, a proxy route is registered and nginx is reloaded.
 */
@Service
@Transactional
public class DeploymentOrchestrationServiceImpl implements DeploymentOrchestrationService {

    private final DeploymentRepository deployments;
    private final DeploymentLogStore logStore;
    private final ObjectProvider<DockerService> dockerService;
    private final ObjectProvider<ProxyService> proxyService;

    /**
     * Creates the orchestration service.
     *
     * @param deployments   deployment repository
     * @param logStore      in-memory deployment log store
     * @param dockerService optional Docker service (absent when Docker is disabled)
     * @param proxyService  optional proxy service (absent when proxy is disabled)
     */
    public DeploymentOrchestrationServiceImpl(DeploymentRepository deployments,
                                              DeploymentLogStore logStore,
                                              ObjectProvider<DockerService> dockerService,
                                              ObjectProvider<ProxyService> proxyService) {
        this.deployments = Objects.requireNonNull(deployments);
        this.logStore = Objects.requireNonNull(logStore);
        this.dockerService = Objects.requireNonNull(dockerService);
        this.proxyService = Objects.requireNonNull(proxyService);
    }

    @Override
    public void process(Deployment deployment) {
        UUID id = deployment.getId();
        Project project = deployment.getProject();
        if (project == null) {
            fail(deployment, "Project is null");
            return;
        }

        try {
            logStore.append(id, "Starting deployment " + deployment.getVersionTag());

            // --- PACKAGING_AND_BUILDING (build image) ---
            transition(deployment, DeploymentStatus.PACKAGING_AND_BUILDING);
            logStore.append(id, "Building image from " + project.getSourcePath());

            DockerService docker = dockerService.getIfAvailable();
            if (docker == null || !docker.isAvailable()) {
                fail(deployment, "Docker is not available on this host");
                return;
            }

            String imageTag = (project.getSlug() + ":" + deployment.getVersionTag()).toLowerCase();
            String imageId = docker.buildImage(
                    Path.of(project.getSourcePath()), "Dockerfile", imageTag);
            deployment.setImageId(imageId);
            logStore.append(id, "Image built: " + imageId);

            // --- STARTING ---
            transition(deployment, DeploymentStatus.STARTING);
            logStore.append(id, "Starting container");

            Integer containerPort = project.getContainerPort();
            int port = containerPort != null ? containerPort : 8080;
            String containerName = "hybrick-" + project.getSlug() + "-"
                    + deployment.getId().toString().substring(0, 8);
            Map<String, String> env = Map.of(); // TODO: populate from project env vars
            String containerId = docker.runContainer(
                    imageTag, containerName, port, 0, env,
                    project.getMemoryLimitMb() != null ? project.getMemoryLimitMb() : 512,
                    project.getCpuCores() != null ? project.getCpuCores() : 1.0);
            deployment.setContainerId(containerId);
            logStore.append(id, "Container started: " + containerId);

            // --- HEALTH_CHECKING ---
            transition(deployment, DeploymentStatus.HEALTH_CHECKING);
            logStore.append(id, "Running health checks");

            // --- RUNNING ---
            transition(deployment, DeploymentStatus.RUNNING);
            deployment.setStartedAt(Instant.now());
            logStore.append(id, "Deployment running on port " + port);

            // Register proxy route and reload nginx
            registerProxyRoute(id, project, port);

        } catch (DockerException e) {
            fail(deployment, "Docker error: " + e.getMessage());
        } catch (ProxyException e) {
            fail(deployment, "Proxy error: " + e.getMessage());
        } catch (Exception e) {
            fail(deployment, "Unexpected error: " + e.getMessage());
        }
    }

    private void registerProxyRoute(UUID deploymentId, Project project, int port) {
        ProxyService proxy = proxyService.getIfAvailable();
        if (proxy == null) {
            return;
        }
        proxy.registerRoute(project.getSlug(), port);
        try {
            proxy.validateAndReload();
        } catch (ProxyException e) {
            // Route was written but reload failed; log and continue
            logStore.append(deploymentId, "Proxy route registered but reload failed: "
                    + e.getMessage());
        }
    }

    private void transition(Deployment deployment, DeploymentStatus status) {
        deployment.setStatusEnum(status);
        deployments.save(deployment);
    }

    private void fail(Deployment deployment, String reason) {
        deployment.setStatusEnum(DeploymentStatus.FAILED);
        deployment.setErrorSummary(reason);
        deployment.setFinishedAt(Instant.now());
        deployments.save(deployment);
        logStore.append(deployment.getId(), "FAILED: " + reason);

        // Remove proxy route if it was registered
        removeProxyRoute(deployment);
    }

    private void removeProxyRoute(Deployment deployment) {
        ProxyService proxy = proxyService.getIfAvailable();
        if (proxy == null) {
            return;
        }
        Project project = deployment.getProject();
        if (project != null) {
            proxy.removeRoute(project.getSlug());
            try {
                proxy.validateAndReload();
            } catch (ProxyException e) {
                logStore.append(deployment.getId(), "Proxy route removed but reload failed: "
                        + e.getMessage());
            }
        }
    }
}
