package io.hybrick.common;

/**
 * Base runtime exception for HyBrick business rules.
 *
 * <p>Thrown when an operation violates a domain invariant (for example, an illegal deployment state
 * transition or an unsupported language slug). Carries a human-readable message that surfaces in
 * RFC 9457 problem responses produced by the global exception handler.
 */
public class ApiException extends RuntimeException {

    public ApiException(String message) {
        super(message);
    }

    public ApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
