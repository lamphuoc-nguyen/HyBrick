package io.hybrick.proxy;

/**
 * Raised when the reverse proxy cannot be updated safely.
 */
public class ProxyException extends RuntimeException {

    public ProxyException(String message) {
        super(message);
    }

    public ProxyException(String message, Throwable cause) {
        super(message, cause);
    }
}
