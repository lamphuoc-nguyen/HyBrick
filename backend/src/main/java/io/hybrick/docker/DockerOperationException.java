package io.hybrick.docker;

/**
 * Raised when the Docker Engine rejects an operation.
 *
 * <p>Carries the original cause so the deployment worker can record a meaningful failure message
 * without leaking stack traces into the API.
 */
public class DockerOperationException extends RuntimeException {

    public DockerOperationException(String message) {
        super(message);
    }

    public DockerOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
