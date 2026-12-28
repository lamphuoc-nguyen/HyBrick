package io.hybrick.deployment.service.impl;

import io.hybrick.deployment.config.DeploymentLogStore;
import io.hybrick.deployment.entity.Deployment;
import io.hybrick.deployment.entity.DeploymentStatus;
import io.hybrick.deployment.repository.DeploymentRepository;
import io.hybrick.deployment.service.DeploymentOrchestrationService;
import io.hybrick.docker.config.DockerException;
import io.hybrick.docker.service.DockerService;
import io.hybrick.envvar.config.SecretCipher;
import io.hybrick.envvar.entity.EnvVariable;
import io.hybrick.envvar.repository.EnvVarRepository;
import io.hybrick.project.entity.Project;
import io.hybrick.proxy.config.ProxyException;
import io.hybrick.proxy.service.ProxyService;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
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

    private static final String DEFAULT_HEALTH_CHECK_PATH = "/";

    private final DeploymentRepository deployments;
    private final DeploymentLogStore logStore;
    private final ObjectProvider<DockerService> dockerService;
    private final ObjectProvider<ProxyService> proxyService;
    private final EnvVarRepository envVarRepository;
    private final SecretCipher secretCipher;
    private final boolean healthCheckEnabled;
    private final String healthCheckPath;
    private final long healthCheckIntervalMs;
    private final long healthCheckTimeoutMs;

    /**
     * Creates the orchestration service.
     *
     * @param deployments          deployment repository
     * @param logStore             in-memory deployment log store
     * @param dockerService        optional Docker service (absent when Docker is disabled)
     * @param proxyService         optional proxy service (absent when proxy is disabled)
     * @param envVarRepository     environment variable repository
     * @param secretCipher         secret cipher for decrypting secret env var values
     * @param healthCheckEnabled   whether health checking is enabled
     * @param healthCheckPath      HTTP path for health checks
     * @param healthCheckIntervalMs interval between health check polls
     * @param healthCheckTimeoutMs  overall timeout for health checks
     */
    public DeploymentOrchestrationServiceImpl(DeploymentRepository deployments,
                                              DeploymentLogStore logStore,
                                              ObjectProvider<DockerService> dockerService,
                                              ObjectProvider<ProxyService> proxyService,
                                              EnvVarRepository envVarRepository,
                                              SecretCipher secretCipher,
                                              @Value("${hybrick.deployment.health-check-enabled:true}")
                                              boolean healthCheckEnabled,
                                              @Value("${hybrick.deployment.health-check-path:/}")
                                              String healthCheckPath,
                                              @Value("${hybrick.deployment.health-check-interval-ms:1000}")
                                              long healthCheckIntervalMs,
                                              @Value("${hybrick.deployment.health-check-timeout-ms:60000}")
                                              long healthCheckTimeoutMs) {
        this.deployments = Objects.requireNonNull(deployments);
        this.logStore = Objects.requireNonNull(logStore);
        this.dockerService = Objects.requireNonNull(dockerService);
        this.proxyService = Objects.requireNonNull(proxyService);
        this.envVarRepository = Objects.requireNonNull(envVarRepository);
        this.secretCipher = Objects.requireNonNull(secretCipher);
        this.healthCheckEnabled = healthCheckEnabled;
        this.healthCheckPath = healthCheckPath;
        this.healthCheckIntervalMs = healthCheckIntervalMs;
        this.healthCheckTimeoutMs = healthCheckTimeoutMs;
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
            // Use the container port as the host port so we know where to health check.
            int hostPort = port;
            String containerName = "hybrick-" + project.getSlug() + "-"
                    + deployment.getId().toString().substring(0, 8);
            Map<String, String> env = buildEnvMap(project);
            String containerId = docker.runContainer(
                    imageTag, containerName, port, hostPort, env,
                    project.getMemoryLimitMb() != null ? project.getMemoryLimitMb() : 512,
                    project.getCpuCores() != null ? project.getCpuCores() : 1.0);
            deployment.setContainerId(containerId);
            deployment.setAssignedPort(hostPort);
            logStore.append(id, "Container started: " + containerId + " on port " + hostPort);

            // --- HEALTH_CHECKING ---
            transition(deployment, DeploymentStatus.HEALTH_CHECKING);
            logStore.append(id, "Running health checks on port " + hostPort);

            if (healthCheckEnabled) {
                boolean healthy = waitForHealthy(hostPort);
                if (!healthy) {
                    fail(deployment, "Health check failed: container did not become healthy "
                            + "within " + healthCheckTimeoutMs + "ms");
                    return;
                }
                logStore.append(id, "Health check passed");
            } else {
                logStore.append(id, "Health check disabled, skipping");
            }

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

    /**
     * Builds the environment variable map for a project, decrypting secret values.
     *
     * @param project the project whose env vars to load
     * @return map of env var key to decrypted value
     */
    private Map<String, String> buildEnvMap(Project project) {
        Map<String, String> env = new HashMap<>();
        for (EnvVariable envVar : envVarRepository.findByProjectOrderByVarKey(project)) {
            String value;
            if (envVar.isSecret()) {
                try {
                    value = secretCipher.decrypt(envVar.getVarValueEnc());
                } catch (IllegalStateException e) {
                    logStore.append(project.getId(),
                            "Failed to decrypt secret env var " + envVar.getVarKey()
                                    + ": " + e.getMessage());
                    value = "";
                }
            } else {
                value = envVar.getVarValueEnc();
            }
            env.put(envVar.getVarKey(), value);
        }
        return env;
    }

    /**
     * Polls the container's health check endpoint until it responds or the timeout expires.
     *
     * @param hostPort the host port the container is listening on
     * @return {@code true} if the health check passed, {@code false} if it timed out
     */
    private boolean waitForHealthy(int hostPort) {
        long deadline = System.currentTimeMillis() + healthCheckTimeoutMs;
        URL healthUrl;
        try {
            healthUrl = new URL("http", "127.0.0.1", hostPort, healthCheckPath);
        } catch (Exception e) {
            return false;
        }

        while (System.currentTimeMillis() < deadline) {
            try {
                HttpURLConnection conn = (HttpURLConnection) healthUrl.openConnection();
                conn.setConnectTimeout(2000);
                conn.setReadTimeout(2000);
                conn.setRequestMethod("GET");
                int responseCode = conn.getResponseCode();
                conn.disconnect();
                // Any HTTP response means the container is listening.
                if (responseCode >= 200 && responseCode < 600) {
                    return true;
                }
            } catch (IOException e) {
                // Container not yet listening; retry.
            }
            sleep(healthCheckIntervalMs);
        }
        return false;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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
