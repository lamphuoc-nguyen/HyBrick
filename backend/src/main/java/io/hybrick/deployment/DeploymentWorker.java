package io.hybrick.deployment;

import io.hybrick.detector.DockerfileGenerator;
import io.hybrick.docker.DockerEngineService;
import io.hybrick.docker.DockerProperties;
import io.hybrick.project.Project;
import io.hybrick.project.ProjectLanguage;
import io.hybrick.project.ProjectService;
import io.hybrick.proxy.ProxyRouter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Polls the deployment queue and drives each deployment through its lifecycle.
 *
 * <p>The worker owns every interaction with the Docker Engine: generating a Dockerfile, building
 * the image, creating the container, publishing the host port and wiring the reverse proxy.
 */
@Component
public class DeploymentWorker {

    private static final Logger log = LoggerFactory.getLogger(DeploymentWorker.class);
    private static final int STOP_TIMEOUT_SECONDS = 10;

    private final DeploymentRepository deploymentRepository;
    private final DeploymentService deploymentService;
    private final ProjectService projectService;
    private final DockerEngineService dockerEngineService;
    private final DockerProperties dockerProperties;
    private final DockerfileGenerator dockerfileGenerator;
    private final LogStreamService logStreamService;
    private final ProxyRouter proxyRouter;
    private final int workerThreads;
    private final int hostPortRangeStart;
    private final int hostPortRangeEnd;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private ExecutorService executor;

    public DeploymentWorker(DeploymentRepository deploymentRepository,
                            DeploymentService deploymentService,
                            ProjectService projectService,
                            DockerEngineService dockerEngineService,
                            DockerProperties dockerProperties,
                            DockerfileGenerator dockerfileGenerator,
                            LogStreamService logStreamService,
                            ProxyRouter proxyRouter,
                            @Value("${hybrick.worker.threads:2}") int workerThreads,
                            @Value("${hybrick.worker.host-port-range-start:20000}") int hostPortRangeStart,
                            @Value("${hybrick.worker.host-port-range-end:20999}") int hostPortRangeEnd) {
        this.deploymentRepository = deploymentRepository;
        this.deploymentService = deploymentService;
        this.projectService = projectService;
        this.dockerEngineService = dockerEngineService;
        this.dockerProperties = dockerProperties;
        this.dockerfileGenerator = dockerfileGenerator;
        this.logStreamService = logStreamService;
        this.proxyRouter = proxyRouter;
        this.workerThreads = workerThreads;
        this.hostPortRangeStart = hostPortRangeStart;
        this.hostPortRangeEnd = hostPortRangeEnd;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        executor = Executors.newFixedThreadPool(workerThreads, runnable -> {
            Thread thread = new Thread(runnable, "hybrick-worker");
            thread.setDaemon(true);
            return thread;
        });
        log.info("Deployment worker started with {} thread(s)", workerThreads);
    }

    /**
     * Claims the next queued deployment and processes it.
     *
     * <p>Called on a schedule by the deployment scheduler. Returns {@code true} when a deployment
     * was claimed.
     */
    @Transactional
    public boolean processNext() {
        if (!running.get() || executor == null) {
            return false;
        }
        List<Deployment> queued = deploymentRepository.findAllByStateOrderByCreatedAtAsc(
                DeploymentState.QUEUED);
        if (queued.isEmpty()) {
            return false;
        }
        Deployment deployment = queued.get(0);
        deploymentRepository.save(deployment);
        executor.submit(() -> process(deployment.getId()));
        return true;
    }

    /** Runs the full lifecycle for a deployment. */
    private void process(String deploymentId) {
        Deployment deployment = deploymentService.require(deploymentId);
        Project project = projectService.require(deployment.getProjectId());

        try {
            transition(deployment, DeploymentState.BUILDING);
            String imageTag = dockerProperties.imageTag(project.getSlug(), deployment.getId());
            deployment.setImageTag(imageTag);
            deployment.setContainerName(dockerProperties.containerName(project.getSlug(),
                    deployment.getId()));

            Path context = Paths.get(project.getSourcePath());
            String dockerfile = ensureDockerfile(project, context);

            dockerEngineService.buildImage(context, dockerfile, imageTag,
                    line -> logStreamService.publish(deploymentId, line));

            transition(deployment, DeploymentState.DEPLOYING);

            int hostPort = allocateHostPort();
            Map<String, String> environment = deploymentService.resolveEnvironment(project.getId());
            String containerId = dockerEngineService.createAndStartContainer(
                    imageTag,
                    deployment.getContainerName(),
                    project.getPort(),
                    hostPort,
                    environment,
                    project.getResources().getCpuCores(),
                    project.getResources().memoryLimitBytes());

            deployment.setContainerId(containerId);
            deployment.setHostPort(hostPort);

            if (!dockerEngineService.awaitRunning(containerId, 60, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Container did not reach the running state in time");
            }

            transition(deployment, DeploymentState.RUNNING);
            proxyRouter.route(project.getSlug(), hostPort);
            startLogPump(deploymentId, containerId);

            log.info("Deployment {} is running on host port {}", deploymentId, hostPort);
        } catch (RuntimeException ex) {
            deploymentService.fail(deployment, describe(ex));
            proxyRouter.remove(project.getSlug());
        }
    }

    /**
     * Stops a running deployment.
     *
     * @param deploymentId deployment to stop
     */
    @Transactional
    public void stop(String deploymentId) {
        Deployment deployment = deploymentService.require(deploymentId);
        Project project = projectService.require(deployment.getProjectId());

        if (deployment.getState().isTerminal()) {
            return;
        }
        if (deployment.getContainerId() != null) {
            dockerEngineService.stopContainer(deployment.getContainerId(), STOP_TIMEOUT_SECONDS);
            dockerEngineService.removeContainer(deployment.getContainerId());
        }
        proxyRouter.remove(project.getSlug());
        deploymentService.transition(deployment, DeploymentState.STOPPED);
    }

    /**
     * Makes sure a usable Dockerfile exists in the build context.
     *
     * @return the Dockerfile name to pass to the Docker build
     */
    private String ensureDockerfile(Project project, Path context) {
        if (project.getDockerfilePath() != null && !project.getDockerfilePath().isBlank()) {
            Path custom = context.resolve(project.getDockerfilePath());
            if (!Files.isRegularFile(custom)) {
                throw new IllegalStateException("Custom Dockerfile not found: " + custom);
            }
            return project.getDockerfilePath();
        }

        Path generated = context.resolve("Dockerfile.hybrick");
        if (!Files.isRegularFile(generated)) {
            ProjectLanguage language = project.getLanguage();
            try {
                Files.writeString(generated,
                        dockerfileGenerator.generate(language, project.getPort()));
                log.info("Generated Dockerfile for project {} at {}", project.getSlug(), generated);
            } catch (IOException ex) {
                throw new UncheckedIOException("Unable to write generated Dockerfile", ex);
            }
        }
        return generated.getFileName().toString();
    }

    /** Finds a free host port inside the configured range. */
    private int allocateHostPort() {
        for (int port = hostPortRangeStart; port <= hostPortRangeEnd; port++) {
            try (ServerSocket socket = new ServerSocket(port)) {
                socket.setReuseAddress(true);
                return port;
            } catch (IOException ignored) {
                // Port is taken, try the next one.
            }
        }
        throw new IllegalStateException(
                "No free host port available in range " + hostPortRangeStart + "-" + hostPortRangeEnd);
    }

    /** Streams container logs into the SSE hub. */
    private void startLogPump(String deploymentId, String containerId) {
        Thread thread = new Thread(() -> {
            try {
                dockerEngineService.logContainerCmd(containerId)
                        .exec(new com.github.dockerjava.core.command.LogContainerResultCallback() {
                            @Override
                            public void onNext(com.github.dockerjava.api.model.Frame frame) {
                                String payload = new String(frame.getPayload(),
                                        java.nio.charset.StandardCharsets.UTF_8);
                                logStreamService.publish(deploymentId, payload.strip());
                            }
                        })
                        .awaitCompletion();
            } catch (RuntimeException ex) {
                log.debug("Log pump for deployment {} stopped: {}", deploymentId, ex.getMessage());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.debug("Log pump for deployment {} was interrupted", deploymentId);
            }
        }, "hybrick-logs-" + deploymentId);
        thread.setDaemon(true);
        thread.start();
    }

    private void transition(Deployment deployment, DeploymentState target) {
        deploymentService.transition(deployment, target);
    }

    private static String describe(Throwable ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return message.length() > 4000 ? message.substring(0, 4000) : message;
    }
}
