package io.hybrick.detector.service.impl;

import io.hybrick.detector.config.DockerfileGenerator;
import io.hybrick.detector.config.LanguageDetector;
import io.hybrick.detector.service.DetectionService;
import io.hybrick.project.config.ProjectLanguage;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link DetectionService}.
 *
 * <p>Delegates to {@link LanguageDetector} for marker-based detection and
 * {@link DockerfileGenerator} for Dockerfile rendering.
 */
@Service
public class DetectionServiceImpl implements DetectionService {

    private final LanguageDetector detector;
    private final DockerfileGenerator generator;

    /**
     * Creates the service.
     *
     * @param detector language detector
     * @param generator Dockerfile generator
     */
    public DetectionServiceImpl(LanguageDetector detector, DockerfileGenerator generator) {
        this.detector = detector;
        this.generator = generator;
    }

    @Override
    public ProjectLanguage detect(Path dir) {
        return detector.detect(dir);
    }

    @Override
    public List<String> detectMarkers(Path dir) {
        try {
            return detector.detectMarkers(dir);
        } catch (java.io.IOException e) {
            return List.of();
        }
    }

    @Override
    public String generateDockerfile(ProjectLanguage language, int port) {
        return generator.generate(language, port);
    }
}
