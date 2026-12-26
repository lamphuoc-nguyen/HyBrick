package io.hybrick.project;

import io.hybrick.common.ApiException;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST controller for project lifecycle: create, read, partial update and delete.
 *
 * <p>All mutating operations are transactional. A duplicate slug yields HTTP 409; an unknown id
 * yields HTTP 404 through a {@link ResponseStatusException}, which the global problem-detail
 * handler renders as RFC 9457 problem JSON. The id path variable is accepted as a string so that
 * malformed UUIDs also surface as HTTP 404 rather than a 400 type-mismatch error.
 */
@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private static final double DEFAULT_CPU_CORES = 1.0;
    private static final int DEFAULT_MEMORY_LIMIT_MB = 512;

    private final ProjectRepository projects;

    public ProjectController(ProjectRepository projects) {
        this.projects = projects;
    }

    /**
     * Creates a new project.
     *
     * @param request the request body carrying name, slug, sourcePath, cpuCores and memoryLimitMb
     * @return the created project with HTTP 201
     * @throws ResponseStatusException HTTP 409 when the slug already exists
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ProjectResponse create(@Valid @RequestBody Map<String, Object> request) {
        String slug = String.valueOf(request.getOrDefault("slug", ""));
        if (projects.existsBySlug(slug)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Slug already exists: " + slug);
        }

        Project project = new Project(
                String.valueOf(request.getOrDefault("name", "")),
                slug,
                String.valueOf(request.getOrDefault("sourcePath", "")),
                asInteger(request.get("containerPort"), 8080),
                asDouble(request.get("cpuCores"), DEFAULT_CPU_CORES),
                asInteger(request.get("memoryLimitMb"), DEFAULT_MEMORY_LIMIT_MB));
        return new ProjectResponse(projects.save(project));
    }

    /**
     * Returns the project with the given id.
     *
     * @throws ResponseStatusException HTTP 404 when no project has that id or the id is not a UUID
     */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ProjectResponse get(@PathVariable String id) {
        return projects.findById(parseUuid(id))
                .map(ProjectResponse::new)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Project not found: " + id));
    }

    /**
     * Partially updates the project with the given id. Only fields present in the request body are
     * changed; absent fields keep their current value.
     *
     * @throws ResponseStatusException HTTP 404 when no project has that id or the id is not a UUID
     */
    @PatchMapping("/{id}")
    @Transactional
    public ProjectResponse patch(@PathVariable String id,
                                 @Valid @RequestBody Map<String, Object> request) {
        UUID uuid = parseUuid(id);
        Project project = projects.findById(uuid)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Project not found: " + id));

        if (request.containsKey("name")) {
            project.setName(String.valueOf(request.get("name")));
        }
        if (request.containsKey("slug")) {
            String slug = String.valueOf(request.get("slug"));
            if (!slug.equals(project.getSlug()) && projects.existsBySlug(slug)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Slug already exists: " + slug);
            }
            project.setSlug(slug);
        }
        if (request.containsKey("cpuCores")) {
            project.setCpuCores(asDouble(request.get("cpuCores"), null));
        }
        if (request.containsKey("memoryLimitMb")) {
            project.setMemoryLimitMb(asInteger(request.get("memoryLimitMb"), null));
        }
        return new ProjectResponse(projects.save(project));
    }

    /**
     * Deletes the project with the given id.
     *
     * @throws ResponseStatusException HTTP 404 when no project has that id or the id is not a UUID
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable String id) {
        UUID uuid = parseUuid(id);
        if (!projects.existsById(uuid)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + id);
        }
        projects.deleteById(uuid);
    }

    private UUID parseUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + id);
        }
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
