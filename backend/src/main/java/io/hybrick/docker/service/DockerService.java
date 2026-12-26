package io.hybrick.docker.service;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Capability for driving the Docker daemon: build images, run and stop containers, and read logs.
 *
 * <p>External Docker operations are performed through this interface so the deployment worker can
 * be tested without a Docker daemon. The default implementation uses docker-java over the Unix
 * socket; alternative implementations (for example a fake for tests) can be swapped in.
 */
public interface DockerService {

    /**
     * Whether Docker is reachable and usable on this host.
     */
    boolean isAvailable();

    /**
     * Builds a Docker image from a source directory.
     *
     * @return the image ID (sha256 digest) of the built image
     * @throws DockerException if the build fails or Docker is unavailable
     */
    String buildImage(Path sourcePath, String dockerfilePath, String imageTag);

    /**
     * Runs a container from an image.
     *
     * @return the container ID
     * @throws DockerException if the container cannot be created or started
     */
    String runContainer(String imageTag, String containerName, int containerPort,
                        int hostPort, Map<String, String> env, long memoryLimitMb,
                        double cpuCores);

    /**
     * Stops a running container gracefully.
     *
     * @throws DockerException if the container cannot be stopped
     */
    void stopContainer(String containerId);

    /**
     * Removes a stopped container.
     *
     * @throws DockerException if the container cannot be removed
     */
    void removeContainer(String containerId);

    /**
     * Returns the container's stdout/stderr log lines.
     *
     * @return log lines, possibly empty
     * @throws DockerException if logs cannot be read
     */
    List<String> streamLogs(String containerId);
}
