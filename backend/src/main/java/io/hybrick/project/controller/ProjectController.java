package io.hybrick.project.controller;

import io.hybrick.project.entity.ProjectResponse;
import io.hybrick.project.service.ProjectService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
 * <p>The controller is thin: it parses path variables, delegates business logic to
 * {@link ProjectService}, and translates service exceptions into HTTP responses. All mutating
 * operations are transactional through the service layer.
 */
@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    /**
     * Creates a new project.
     *
     * @param request the request body carrying name, slug, sourcePath, cpuCores and memoryLimitMb
     * @return the created project with HTTP 201
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse create(@Valid @RequestBody Map<String, Object> request) {
        return projectService.create(request);
    }

    /**
     * Returns the project with the given id.
     */
    @GetMapping("/{id}")
    public ProjectResponse get(@PathVariable String id) {
        return projectService.get(parseUuid(id));
    }

    /**
     * Partially updates the project with the given id.
     */
    @PatchMapping("/{id}")
    public ProjectResponse patch(@PathVariable String id,
                                 @Valid @RequestBody Map<String, Object> request) {
        return projectService.patch(parseUuid(id), request);
    }

    /**
     * Deletes the project with the given id.
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        projectService.delete(parseUuid(id));
    }

    private UUID parseUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + id);
        }
    }
}
