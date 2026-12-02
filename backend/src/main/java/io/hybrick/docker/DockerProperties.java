package io.hybrick.docker;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for talking to the Docker Engine.
 *
 * @param socketPath  path to the Docker Engine unix socket
 * @param imagePrefix prefix applied to every image HyBrick builds
 * @param network     Docker network the created containers are attached to
 * @param buildTimeoutMinutes maximum duration of a single image build
 * @param enabled     whether the Docker integration is active
 */
@ConfigurationProperties(prefix = "hybrick.docker")
public record DockerProperties(
        String socketPath,
        String imagePrefix,
        String network,
        int buildTimeoutMinutes,
        boolean enabled) {

    public DockerProperties {
        if (socketPath == null || socketPath.isBlank()) {
            socketPath = "/var/run/docker.sock";
        }
        if (imagePrefix == null || imagePrefix.isBlank()) {
            imagePrefix = "hybrick";
        }
        if (network == null || network.isBlank()) {
            network = "bridge";
        }
        if (buildTimeoutMinutes <= 0) {
            buildTimeoutMinutes = 20;
        }
    }

    /**
     * Returns the socket path without any URI scheme prefix.
     *
     * <p>Operators may configure the socket either as a bare path
     * ({@code /var/run/docker.sock}) or as a full URI
     * ({@code unix:///var/run/docker.sock}). Both forms are accepted.
     */
    public String normalizedSocketPath() {
        String value = socketPath.trim();
        if (value.startsWith("unix://")) {
            value = value.substring("unix://".length());
        }
        return value;
    }

    /** Builds the fully qualified image tag for a project and deployment. */
    public String imageTag(String slug, String deploymentId) {
        return imagePrefix + "/" + slug + ":" + deploymentId;
    }

    /** Builds the container name for a deployment. */
    public String containerName(String slug, String deploymentId) {
        return imagePrefix + "-" + slug + "-" + deploymentId;
    }
}
