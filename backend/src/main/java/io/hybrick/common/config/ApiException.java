package io.hybrick.common.config;

import org.springframework.http.HttpStatus;

/**
 * Base runtime exception for HyBrick business rules.
 *
 * <p>Thrown when an operation violates a domain invariant (for example, an illegal deployment state
 * transition or an unsupported language slug). Carries a human-readable message and an HTTP status
 * that surfaces in RFC 9457 problem responses produced by the global exception handler.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    /**
     * Creates an exception with HTTP 400 (default status for business-rule violations).
     *
     * @param message the human-readable message
     */
    public ApiException(String message) {
        this(message, HttpStatus.BAD_REQUEST);
    }

    /**
     * Creates an exception with the given HTTP status.
     *
     * @param message the human-readable message
     * @param status  the HTTP status to associate with this error
     */
    public ApiException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    /**
     * Creates an exception with the given HTTP status and cause.
     *
     * @param message the human-readable message
     * @param status  the HTTP status to associate with this error
     * @param cause   the underlying cause
     */
    public ApiException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    /**
     * Creates an exception with a cause and HTTP 400 (default status).
     *
     * @param message the human-readable message
     * @param cause   the underlying cause
     */
    public ApiException(String message, Throwable cause) {
        this(message, HttpStatus.BAD_REQUEST, cause);
    }

    /**
     * Returns the HTTP status associated with this error.
     */
    public HttpStatus getStatus() {
        return status;
    }
}
