package io.hybrick.docker.config;

/**
 * Thrown when a Docker operation fails.
 */
public class DockerException extends RuntimeException {

    public DockerException(String message) {
        super(message);
    }

    public DockerException(String message, Throwable cause) {
        super(message, cause);
    }
}
