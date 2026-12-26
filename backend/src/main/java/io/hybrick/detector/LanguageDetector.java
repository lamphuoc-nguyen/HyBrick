package io.hybrick.detector;

import io.hybrick.project.ProjectLanguage;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Detects the programming language of a project directory from its marker files.
 *
 * <p>When several markers are present, the first matching language in precedence order wins:
 * node, python, go, java, ruby, php, rust, static, unknown. A missing directory resolves to
 * {@link ProjectLanguage#UNKNOWN}.
 */
@Component
public class LanguageDetector {

    private static final Map<String, ProjectLanguage> MARKERS = new LinkedHashMap<>();

    static {
        MARKERS.put("package.json", ProjectLanguage.NODE);
        MARKERS.put("requirements.txt", ProjectLanguage.PYTHON);
        MARKERS.put("go.mod", ProjectLanguage.GO);
        MARKERS.put("pom.xml", ProjectLanguage.JAVA);
        MARKERS.put("Gemfile", ProjectLanguage.RUBY);
        MARKERS.put("composer.json", ProjectLanguage.PHP);
        MARKERS.put("Cargo.toml", ProjectLanguage.RUST);
        MARKERS.put("index.html", ProjectLanguage.STATIC);
    }

    /**
     * Detects the language of the directory at {@code dir}.
     *
     * @param dir the project root directory
     * @return the detected language, or {@link ProjectLanguage#UNKNOWN} if no marker matches or the
     *         directory does not exist
     */
    public ProjectLanguage detect(Path dir) {
        if (!Files.isDirectory(dir)) {
            return ProjectLanguage.UNKNOWN;
        }
        for (Map.Entry<String, ProjectLanguage> entry : MARKERS.entrySet()) {
            if (Files.isRegularFile(dir.resolve(entry.getKey()))) {
                return entry.getValue();
            }
        }
        return ProjectLanguage.UNKNOWN;
    }

    /**
     * Returns the names of all marker files found in the directory, in marker-map order.
     *
     * @param dir the project root directory
     * @return list of marker filenames present in the directory
     * @throws IOException if the directory cannot be read
     */
    public List<String> detectMarkers(Path dir) throws IOException {
        List<String> found = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return found;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                String name = entry.getFileName().toString();
                if (MARKERS.containsKey(name) && Files.isRegularFile(entry)) {
                    found.add(name);
                }
            }
        }
        return found;
    }
}
