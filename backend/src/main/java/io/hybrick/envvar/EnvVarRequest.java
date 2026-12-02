package io.hybrick.envvar;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A single environment variable definition supplied by the client.
 *
 * @param key      Variable name, e.g. {@code DATABASE_URL}
 * @param value    Value to set; encrypted at rest when {@code secret} is true
 * @param secret   Whether the value must be encrypted and masked in API responses
 */
public record EnvVarRequest(
        @NotBlank
        @Pattern(regexp = "[A-Za-z_][A-Za-z0-9_]*",
                message = "must be a valid environment variable name")
        @Size(max = 256)
        String key,
        @Size(max = 8192) String value,
        boolean secret) {
}
