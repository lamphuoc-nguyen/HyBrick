package io.hybrick.project;

import java.time.Instant;

/**
 * API representation of a project.
 *
 * @param id           Internal identifier
 * @param name         Display name
 * @param slug         URL-safe identifier
 * @param language     Detected or configured language
 * @param port         Container port the app listens on
 * @param sourcePath   Absolute path on the host
 * @param dockerfilePath Custom Dockerfile path, if any
 * @param cpuCores     CPU ceiling in fractional cores
 * @param memoryLimitMb Memory ceiling in mebibytes
 * @param createdAt    Creation timestamp
 * @param updatedAt    Last modification timestamp
 */
public record ProjectResponse(
        String id,
        String name,
        String slug,
        String language,
        int port,
        String sourcePath,
        String dockerfilePath,
        double cpuCores,
        long memoryLimitMb,
        Instant createdAt,
        Instant updatedAt) {

    public static ProjectResponse from(Project project) {
        ResourceLimits limits = project.getResources();
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getSlug(),
                project.getLanguage().slug(),
                project.getPort(),
                project.getSourcePath(),
                project.getDockerfilePath(),
                limits.getCpuCores(),
                limits.getMemoryLimitMb(),
                project.getCreatedAt(),
                project.getUpdatedAt());
    }
}
