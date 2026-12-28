package io.hybrick.envvar.config;

/**
 * Public representation of an environment variable returned by the REST API.
 *
 * <p>For secret variables the {@code value} is masked (\"********\") and {@code masked} is true, so
 * plaintext secrets never leave the control plane.
 */
public record EnvVarResponse(String key, String value, boolean secret, boolean masked) {
}
