package io.hybrick.project;

import io.hybrick.detector.LanguageDetector;
import io.hybrick.common.ApiException;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

    private static final Logger log = LoggerFactory.getLogger(ProjectService.class);

    private final ProjectRepository projectRepository;
    private final LanguageDetector languageDetector;

    public ProjectService(ProjectRepository projectRepository, LanguageDetector languageDetector) {
        this.projectRepository = projectRepository;
        this.languageDetector = languageDetector;
    }

    @Transactional
    public Project create(CreateProjectRequest request) {
        if (projectRepository.existsBySlug(request.slug())) {
            throw ApiException.conflict("A project with slug '" + request.slug() + "' already exists");
        }

        Path sourcePath = Paths.get(request.sourcePath()).toAbsolutePath().normalize();
        if (!java.nio.file.Files.isDirectory(sourcePath)) {
            throw ApiException.badRequest("sourcePath '" + sourcePath + "' is not an existing directory");
        }

        ProjectLanguage language = request.language() == null || request.language().isBlank()
                ? languageDetector.detect(sourcePath)
                : ProjectLanguage.fromSlug(request.language());

        int port = request.port() != null ? request.port() : language.defaultPort();
        ResourceLimits resources = new ResourceLimits(
                request.cpuCores() != null ? request.cpuCores() : 1.0D,
                request.memoryLimitMb() != null ? request.memoryLimitMb() : 512L);

        Project project = new Project(request.name(), request.slug(), language, port,
                sourcePath.toString(), request.dockerfilePath(), resources);
        Project saved = projectRepository.save(project);
        log.info("Created project {} ({}) language={} port={}", saved.getSlug(), saved.getId(),
                saved.getLanguage(), saved.getPort());
        return saved;
    }

    @Transactional(readOnly = true)
    public Project require(String id) {
        return projectRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Project", id));
    }

    @Transactional(readOnly = true)
    public java.util.List<Project> list() {
        return projectRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public Project update(String id, UpdateProjectRequest request) {
        Project project = require(id);

        if (request.name() != null) {
            project.setName(request.name());
        }
        if (request.language() != null) {
            project.setLanguage(ProjectLanguage.fromSlug(request.language()));
        }
        if (request.port() != null) {
            project.setPort(request.port());
        }
        if (request.sourcePath() != null) {
            project.setSourcePath(Paths.get(request.sourcePath()).toAbsolutePath().normalize().toString());
        }
        if (request.dockerfilePath() != null) {
            project.setDockerfilePath(request.dockerfilePath());
        }
        if (request.cpuCores() != null || request.memoryLimitMb() != null) {
            ResourceLimits current = project.getResources();
            ResourceLimits updated = new ResourceLimits(
                    request.cpuCores() != null ? request.cpuCores() : current.getCpuCores(),
                    request.memoryLimitMb() != null ? request.memoryLimitMb() : current.getMemoryLimitMb());
            project.setResources(updated);
        }
        return projectRepository.save(project);
    }

    @Transactional
    public void delete(String id) {
        Project project = require(id);
        projectRepository.delete(project);
        log.info("Deleted project {} ({})", project.getSlug(), project.getId());
    }
}
