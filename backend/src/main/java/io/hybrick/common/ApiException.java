package io.hybrick.common;

/**
 * Base class for all errors that are safe to surface to API clients.
 *
 * <p>The {@link #getStatus()} value is translated directly into an HTTP status code by
 * {@link GlobalExceptionHandler}.
 */
public class ApiException extends RuntimeException {

    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public ApiException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }

    public static ApiException notFound(String what, Object id) {
        return new ApiException(404, what + " '" + id + "' was not found");
    }

    public static ApiException badRequest(String message) {
        return new ApiException(400, message);
    }

    public static ApiException conflict(String message) {
        return new ApiException(409, message);
    }
}
