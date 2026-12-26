package io.hybrick.detector.service;

import io.hybrick.detector.config.LanguageDetector;
import io.hybrick.project.config.ProjectLanguage;
import java.nio.file.Path;
import java.util.List;

/**
 * Business logic for language detection and Dockerfile generation.
 *
 * <p>Service layer combines {@link LanguageDetector} and {@link DockerfileGenerator} into a
 * single detection API used by the deployment pipeline.
 */
public interface DetectionService {

    /**
     * Detects the language of the directory at {@code dir}.
     *
     * @return the detected language, or {@link ProjectLanguage#UNKNOWN} if no marker matches
     */
    ProjectLanguage detect(Path dir);

    /**
     * Returns the names of all marker files found in the directory.
     *
     * @return list of marker filenames present in the directory
     */
    List<String> detectMarkers(Path dir);

    /**
     * Generates a Dockerfile for the given language and container port.
     *
     * @return a Dockerfile as a string, never blank
     */
    String generateDockerfile(ProjectLanguage language, int port);
}
