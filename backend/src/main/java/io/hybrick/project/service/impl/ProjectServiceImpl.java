package io.hybrick.project.service.impl;

import io.hybrick.common.config.ApiException;
import io.hybrick.project.entity.Project;
import io.hybrick.project.entity.ProjectResponse;
import io.hybrick.project.repository.ProjectRepository;
import io.hybrick.project.service.ProjectService;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link ProjectService}.
 *
 * <p>Owns project business rules: slug uniqueness, field defaulting (cpuCores = 1.0,
 * memoryLimitMb = 512, containerPort = 8080), and translation of domain entities to API response
 * records.
 */
@Service
@Transactional
public class ProjectServiceImpl implements ProjectService {

    private static final double DEFAULT_CPU_CORES = 1.0;
    private static final int DEFAULT_MEMORY_LIMIT_MB = 512;
    private static final int DEFAULT_CONTAINER_PORT = 8080;

    private final ProjectRepository projects;

    /**
     * Creates the service.
     *
     * @param projects project repository
     */
    public ProjectServiceImpl(ProjectRepository projects) {
        this.projects = projects;
    }

    @Override
    public ProjectResponse create(Map<String, Object> request) {
        String slug = String.valueOf(request.getOrDefault("slug", ""));
        if (projects.existsBySlug(slug)) {
            throw new ApiException("Slug already exists: " + slug, HttpStatus.CONFLICT);
        }

        Project project = new Project(
                String.valueOf(request.getOrDefault("name", "")),
                slug,
                String.valueOf(request.getOrDefault("sourcePath", "")),
                asInteger(request.get("containerPort"), DEFAULT_CONTAINER_PORT),
                asDouble(request.get("cpuCores"), DEFAULT_CPU_CORES),
                asInteger(request.get("memoryLimitMb"), DEFAULT_MEMORY_LIMIT_MB));
        return new ProjectResponse(projects.save(project));
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectResponse get(UUID id) {
        return projects.findById(id)
                .map(ProjectResponse::new)
                .orElseThrow(() -> new ApiException("Project not found: " + id,
                        HttpStatus.NOT_FOUND));
    }

    @Override
    public ProjectResponse patch(UUID id, Map<String, Object> request) {
        Project project = projects.findById(id)
                .orElseThrow(() -> new ApiException("Project not found: " + id,
                        HttpStatus.NOT_FOUND));

        if (request.containsKey("name")) {
            project.setName(String.valueOf(request.get("name")));
        }
        if (request.containsKey("slug")) {
            String slug = String.valueOf(request.get("slug"));
            if (!slug.equals(project.getSlug()) && projects.existsBySlug(slug)) {
                throw new ApiException("Slug already exists: " + slug,
                        HttpStatus.CONFLICT);
            }
            project.setSlug(slug);
        }
        if (request.containsKey("cpuCores")) {
            project.setCpuCores(asDouble(request.get("cpuCores"), null));
        }
        if (request.containsKey("memoryLimitMb")) {
            project.setMemoryLimitMb(asInteger(request.get("memoryLimitMb"), null));
        }
        if (request.containsKey("containerPort")) {
            project.setContainerPort(asInteger(request.get("containerPort"), null));
        }
        return new ProjectResponse(projects.save(project));
    }

    @Override
    public void delete(UUID id) {
        if (!projects.existsById(id)) {
            throw new ApiException("Project not found: " + id, HttpStatus.NOT_FOUND);
        }
        projects.deleteById(id);
    }

    private static Double asDouble(Object value, Double defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return Double.valueOf(String.valueOf(value));
    }

    private static Integer asInteger(Object value, Integer defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.valueOf(String.valueOf(value));
    }
}
