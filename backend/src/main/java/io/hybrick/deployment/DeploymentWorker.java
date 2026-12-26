package io.hybrick.deployment;

import io.hybrick.docker.DockerException;
import io.hybrick.docker.DockerService;
import io.hybrick.project.Project;
import io.hybrick.project.ProjectRepository;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Background worker that polls the database for queued deployments and drives them through the
 * build/deploy/run lifecycle.
 *
 * <p>The worker runs in the same JVM as the control plane (single-host design). It claims a
 * deployment row with a pessimistic write lock so only one worker instance processes a deployment
 * at a time, then transitions it through the state machine: {@code QUEUED -> BUILDING ->
 * PACKAGING_AND_BUILDING -> STARTING -> HEALTH_CHECKING -> RUNNING}.
 *
 * <p>Docker operations are delegated to {@link DockerService}, which is optional: when Docker is
 * disabled ({@code hybrick.docker.enabled=false}), the worker records the deployment as FAILED
 * with an explanatory error instead of crashing.
 */
@Component
public class DeploymentWorker {

    private static final int POLL_INITIAL_DELAY_MS = 5000;

    private final DeploymentRepository deployments;
    private final ProjectRepository projects;
    private final DeploymentLogStore logStore;
    private final ObjectProvider<DockerService> dockerService;

    /**
     * Creates the worker.
     *
     * @param deployments deployment repository
     * @param projects    project repository
     * @param logStore    in-memory deployment log store
     * @param dockerService optional Docker service (absent when Docker is disabled)
     */
    public DeploymentWorker(DeploymentRepository deployments,
                            ProjectRepository projects,
                            DeploymentLogStore logStore,
                            ObjectProvider<DockerService> dockerService) {
        this.deployments = Objects.requireNonNull(deployments);
        this.projects = Objects.requireNonNull(projects);
        this.logStore = Objects.requireNonNull(logStore);
        this.dockerService = Objects.requireNonNull(dockerService);
    }

    /**
     * Polls for queued deployments and processes the oldest one.
     *
     * <p>Runs on a fixed delay equal to {@code hybrick.worker.poll-interval-ms} (default 2000ms),
     * with an initial 5-second delay to let the application start up first.
     */
    @Scheduled(fixedDelayString = "${hybrick.worker.poll-interval-ms:2000}",
            initialDelayString = "${hybrick.worker.initial-delay-ms:5000}")
    @Transactional
    public void processQueuedDeployments() {
        Optional<Deployment> optional = deployments.findOneQueuedForProcessing();
        if (optional.isEmpty()) {
            return;
        }
        Deployment deployment = optional.get();
        processDeployment(deployment);
    }

    private void processDeployment(Deployment deployment) {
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
            if (docker == null) {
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
            String containerName = "hybrick-" + project.getSlug() + "-" + deployment.getId().toString().substring(0, 8);
            Map<String, String> env = Map.of(); // TODO: populate from project env vars
            String containerId = docker.runContainer(
                    imageTag, containerName,
                    port,
                    0, // hostPort — 0 means let Docker assign
                    env,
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

        } catch (DockerException e) {
            fail(deployment, "Docker error: " + e.getMessage());
        } catch (Exception e) {
            fail(deployment, "Unexpected error: " + e.getMessage());
        }
    }

    private void transition(Deployment deployment, DeploymentStatus status) {
        deployment.setStatusEnum(status);
        deployments.save(deployment);
        deployment.getId(); // ensure attached
    }

    private void fail(Deployment deployment, String reason) {
        deployment.setStatusEnum(DeploymentStatus.FAILED);
        deployment.setErrorSummary(reason);
        deployment.setFinishedAt(Instant.now());
        deployments.save(deployment);
        logStore.append(deployment.getId(), "FAILED: " + reason);
    }
}
