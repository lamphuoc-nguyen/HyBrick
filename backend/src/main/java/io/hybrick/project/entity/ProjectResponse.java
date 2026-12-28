package io.hybrick.project.entity;

import java.util.UUID;

/**
 * Public representation of a project returned by the REST API.
 *
 * <p>Immutable record; Jackson serialises all components so the API response matches the fields
 * asserted by the integration tests. The id is exposed as a string so it can be used directly in
 * URLs and asserted with string matchers.
 */
public record ProjectResponse(String id, String name, String slug, Double cpuCores,
                              Integer memoryLimitMb) {

    public ProjectResponse(Project project) {
        this(project.getId() != null ? project.getId().toString() : null,
                project.getName(), project.getSlug(),
                project.getCpuCores(), project.getMemoryLimitMb());
    }
}
