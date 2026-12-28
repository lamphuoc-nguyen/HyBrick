package io.hybrick.project.service;

import io.hybrick.common.config.ApiException;
import io.hybrick.project.entity.ProjectResponse;
import java.util.Map;
import java.util.UUID;

/**
 * Business logic for project lifecycle: create, read, partial update and delete.
 *
 * <p>Service layer sits between the REST controller and the JPA repository. It owns validation,
 * defaulting and slug-uniqueness rules so controllers remain thin.
 */
public interface ProjectService {

    /**
     * Creates a new project.
     *
     * @param request the request body carrying name, slug, sourcePath, cpuCores and memoryLimitMb
     * @return the created project response
     * @throws ApiException when the slug already exists
     */
    ProjectResponse create(Map<String, Object> request);

    /**
     * Returns the project with the given id.
     *
     * @throws ApiException when no project has that id
     */
    ProjectResponse get(UUID id);

    /**
     * Partially updates the project with the given id.
     *
     * @throws ApiException when no project has that id or the slug already exists
     */
    ProjectResponse patch(UUID id, Map<String, Object> request);

    /**
     * Deletes the project with the given id.
     *
     * @throws ApiException when no project has that id
     */
    void delete(UUID id);
}
