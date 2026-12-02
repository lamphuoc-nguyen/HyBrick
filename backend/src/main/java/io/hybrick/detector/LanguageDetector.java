package io.hybrick.detector;

import io.hybrick.project.ProjectLanguage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Infers the language of an application from the files present in its source tree.
 *
 * <p>Detection is marker-file based: the first language whose marker exists wins. The order of
 * the marker list therefore encodes the precedence rules (for example {@code package.json} is
 * checked before {@code requirements.txt} so a Node project with a Python helper script is still
 * treated as Node).
 */
@Component
public class LanguageDetector {

    /**
     * Marker files per language, in precedence order.
     *
     * <p>Every entry in a row is an equally valid signal for that language. The map preserves
     * insertion order so that the precedence is deterministic across JVM runs.
     */
    private static final Map<ProjectLanguage, List<String>> MARKERS = createMarkers();

    private static Map<ProjectLanguage, List<String>> createMarkers() {
        Map<ProjectLanguage, List<String>> markers = new LinkedHashMap<>();
        markers.put(ProjectLanguage.NODE, List.of("package.json"));
        markers.put(ProjectLanguage.PYTHON, List.of("requirements.txt", "pyproject.toml", "Pipfile",
                "setup.py", "poetry.lock"));
        markers.put(ProjectLanguage.GO, List.of("go.mod", "go.sum"));
        markers.put(ProjectLanguage.JAVA, List.of("pom.xml", "build.gradle", "build.gradle.kts"));
        markers.put(ProjectLanguage.RUBY, List.of("Gemfile", "Gemfile.lock"));
        markers.put(ProjectLanguage.PHP, List.of("composer.json", "composer.lock"));
        markers.put(ProjectLanguage.RUST, List.of("Cargo.toml", "Cargo.lock"));
        markers.put(ProjectLanguage.STATIC, List.of("index.html"));
        return Collections.unmodifiableMap(markers);
    }

    /**
     * Detects the language of the source tree at {@code sourcePath}.
     *
     * @param sourcePath directory containing the application source
     * @return the detected language, or {@link ProjectLanguage#UNKNOWN} when no marker matches
     */
    public ProjectLanguage detect(Path sourcePath) {
        if (sourcePath == null || !Files.isDirectory(sourcePath)) {
            return ProjectLanguage.UNKNOWN;
        }
        for (Map.Entry<ProjectLanguage, List<String>> entry : MARKERS.entrySet()) {
            for (String marker : entry.getValue()) {
                if (Files.exists(sourcePath.resolve(marker))) {
                    return entry.getKey();
                }
            }
        }
        return ProjectLanguage.UNKNOWN;
    }

    /**
     * Returns the marker files that were actually found, useful for diagnostics and for the API
     * response that explains why a language was chosen.
     *
     * @param sourcePath directory containing the application source
     * @return marker file names present in the tree
     */
    public List<String> detectMarkers(Path sourcePath) {
        if (sourcePath == null || !Files.isDirectory(sourcePath)) {
            return List.of();
        }
        return MARKERS.values().stream()
                .flatMap(List::stream)
                .filter(marker -> Files.exists(sourcePath.resolve(marker)))
                .distinct()
                .toList();
    }
}
