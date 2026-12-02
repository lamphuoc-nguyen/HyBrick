package io.hybrick.project;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a project.
 *
 * @param name          Human readable display name
 * @param slug          URL-safe identifier, unique per installation
 * @param language      Optional explicit language; when omitted the detector infers it
 * @param port          Optional container port; defaults to the language default
 * @param sourcePath    Absolute path on the host containing the application source
 * @param dockerfilePath Optional path to a custom Dockerfile relative to {@code sourcePath}
 * @param cpuCores      Optional CPU ceiling in fractional cores
 * @param memoryLimitMb Optional memory ceiling in mebibytes
 */
public record CreateProjectRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank
        @Pattern(regexp = "[a-z0-9](?:[a-z0-9-]{0,78}[a-z0-9])?",
                message = "must be lowercase alphanumeric with dashes, e.g. my-app")
        String slug,
        String language,
        @Min(1) @Max(65535) Integer port,
        @NotBlank @Size(max = 1024) String sourcePath,
        @Size(max = 1024) String dockerfilePath,
        @DecimalMin("0.1") @DecimalMax("8.0") Double cpuCores,
        @Min(64) @Max(8192) Long memoryLimitMb) {
}
