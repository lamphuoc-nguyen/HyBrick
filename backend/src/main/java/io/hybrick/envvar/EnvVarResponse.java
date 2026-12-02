package io.hybrick.envvar;

import java.time.Instant;

/**
 * API representation of an environment variable.
 *
 * <p>Secret values are replaced with a fixed mask before leaving the service layer, so the
 * ciphertext never reaches a client.
 *
 * @param key      Variable name
 * @param value    Value, or the mask when {@code secret} is true
 * @param secret   Whether the value is stored encrypted
 * @param masked   Whether {@code value} was masked in this response
 * @param updatedAt Last modification timestamp
 */
public record EnvVarResponse(
        String key,
        String value,
        boolean secret,
        boolean masked,
        Instant updatedAt) {

    static final String MASK = "********";

    static EnvVarResponse masked(EnvVar envVar) {
        boolean secret = envVar.isSecret();
        return new EnvVarResponse(
                envVar.getKey(),
                secret ? MASK : envVar.getValue(),
                secret,
                secret,
                envVar.getUpdatedAt());
    }
}
