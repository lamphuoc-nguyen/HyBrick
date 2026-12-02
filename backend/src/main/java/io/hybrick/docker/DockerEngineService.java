package io.hybrick.docker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.BuildImageResultCallback;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.command.LogContainerCmd;
import com.github.dockerjava.api.model.BuildResponseItem;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.Ports;
import com.github.dockerjava.api.model.PruneType;
import com.github.dockerjava.api.model.RestartPolicy;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Thin wrapper around the Docker Engine API used by the deployment worker.
 *
 * <p>All methods are blocking; the worker calls them from its own thread so the HTTP request
 * thread is never blocked on a long image build.
 */
@Component
public class DockerEngineService {

    private static final Logger log = LoggerFactory.getLogger(DockerEngineService.class);

    private final DockerClient dockerClient;
    private final DockerProperties properties;

    public DockerEngineService(DockerClient dockerClient, DockerProperties properties) {
        this.dockerClient = dockerClient;
        this.properties = properties;
    }

    /**
     * Builds an image from a source directory.
     *
     * @param context       directory containing the build context
     * @param dockerfile    Dockerfile name relative to the context
     * @param imageTag      fully qualified tag for the resulting image
     * @param logConsumer   receives the build output as it is produced
     */
    public void buildImage(Path context, String dockerfile, String imageTag, Consumer<String> logConsumer) {
        log.info("Building image {} from {}", imageTag, context);
        BuildImageResultCallback callback = new BuildImageResultCallback() {
            @Override
            public void onNext(BuildResponseItem item) {
                String message = item.getStream();
                if (message == null && item.getErrorDetail() != null) {
                    message = item.getErrorDetail().getMessage();
                }
                if (message != null && !message.isBlank()) {
                    logConsumer.accept(message.strip());
                }
            }
        };

        try {
            dockerClient.buildImageCmd()
                    .withBaseDirectory(context.toFile())
                    .withDockerfile(context.resolve(dockerfile).toFile())
                    .withTags(Set.of(imageTag))
                    .withNoCache(false)
                    .withRemove(true)
                    .exec(callback)
                    .awaitImageId();
        } catch (RuntimeException ex) {
            throw new DockerOperationException("Image build failed for " + imageTag, ex);
        } finally {
            try {
                callback.close();
            } catch (Exception ignored) {
                // Callback close failures do not change the outcome of the build.
            }
        }
    }

    /**
     * Creates and starts a container for a built image.
     *
     * @param imageTag      image to run
     * @param containerName name to assign
     * @param containerPort port the application listens on inside the container
     * @param hostPort      port to publish on the host
     * @param env           environment variables to inject
     * @param cpuCores      CPU ceiling in fractional cores
     * @param memoryBytes   memory ceiling in bytes
     * @return the container id
     */
    public String createAndStartContainer(String imageTag, String containerName, int containerPort,
                                          int hostPort, Map<String, String> env, double cpuCores,
                                          long memoryBytes) {
        try {
            ExposedPort exposed = ExposedPort.tcp(containerPort);
            Ports ports = new Ports();
            ports.bind(exposed, Ports.Binding.bindPort(hostPort));

            HostConfig hostConfig = HostConfig.newHostConfig()
                    .withPortBindings(ports)
                    .withMemory(memoryBytes)
                    .withNanoCPUs(Math.round(cpuCores * 1_000_000_000D))
                    .withRestartPolicy(RestartPolicy.noRestart())
                    .withNetworkMode(properties.network());

            List<String> environment = env.entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue())
                    .toList();

            CreateContainerResponse created = dockerClient.createContainerCmd(imageTag)
                    .withName(containerName)
                    .withExposedPorts(exposed)
                    .withHostConfig(hostConfig)
                    .withEnv(environment)
                    .exec();

            dockerClient.startContainerCmd(created.getId()).exec();
            log.info("Started container {} ({}) on host port {}", containerName, created.getId(), hostPort);
            return created.getId();
        } catch (RuntimeException ex) {
            throw new DockerOperationException("Failed to start container " + containerName, ex);
        }
    }

    /** Stops a container, allowing a grace period before the engine force-kills it. */
    public void stopContainer(String containerId, int timeoutSeconds) {
        try {
            dockerClient.stopContainerCmd(containerId)
                    .withTimeout(timeoutSeconds)
                    .exec();
            log.info("Stopped container {}", containerId);
        } catch (RuntimeException ex) {
            throw new DockerOperationException("Failed to stop container " + containerId, ex);
        }
    }

    /** Removes a container and its anonymous volumes. */
    public void removeContainer(String containerId) {
        try {
            dockerClient.removeContainerCmd(containerId)
                    .withForce(true)
                    .withRemoveVolumes(true)
                    .exec();
        } catch (RuntimeException ex) {
            log.warn("Failed to remove container {}: {}", containerId, ex.getMessage());
        }
    }

    /** Inspects a container, returning {@code null} when it no longer exists. */
    public InspectContainerResponse inspect(String containerId) {
        try {
            return dockerClient.inspectContainerCmd(containerId).exec();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Returns {@code true} when the container exists and is running. */
    public boolean isRunning(String containerId) {
        InspectContainerResponse response = inspect(containerId);
        return response != null && response.getState() != null
                && Boolean.TRUE.equals(response.getState().getRunning());
    }

    /**
     * Creates a log streaming command for a container.
     *
     * @param containerId container to stream from
     * @return a configured command the caller can execute
     */
    public LogContainerCmd logContainerCmd(String containerId) {
        return dockerClient.logContainerCmd(containerId)
                .withStdOut(true)
                .withStdErr(true)
                .withFollowStream(true)
                .withTimestamps(true);
    }

    /** Removes images that are no longer referenced by any container. */
    public void pruneImages() {
        try {
            dockerClient.pruneCmd(PruneType.IMAGES).withDangling(true).exec();
        } catch (RuntimeException ex) {
            log.warn("Image prune failed: {}", ex.getMessage());
        }
    }

    /** Removes the build cache accumulated by previous builds. */
    public void pruneBuildCache() {
        try {
            dockerClient.pruneCmd(PruneType.BUILD).exec();
        } catch (RuntimeException ex) {
            log.warn("Build cache prune failed: {}", ex.getMessage());
        }
    }

    /** Waits for the container to report running, up to the supplied timeout. */
    public boolean awaitRunning(String containerId, long timeout, TimeUnit unit) {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (System.nanoTime() < deadline) {
            if (isRunning(containerId)) {
                return true;
            }
            try {
                Thread.sleep(250L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }
}
