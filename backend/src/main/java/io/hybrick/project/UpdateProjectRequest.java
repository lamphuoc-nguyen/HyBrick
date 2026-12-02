package io.hybrick.project;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Request body for patching a project. Every field is optional; {@code null} means "leave as is".
 */
public record UpdateProjectRequest(
        @Size(max = 120) String name,
        String language,
        @Min(1) @Max(65535) Integer port,
        @Size(max = 1024) String sourcePath,
        @Size(max = 1024) String dockerfilePath,
        @DecimalMin("0.1") @DecimalMax("8.0") Double cpuCores,
        @Min(64) @Max(8192) Long memoryLimitMb) {
}
