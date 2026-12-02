package io.hybrick.detector;

import io.hybrick.common.ApiException;
import io.hybrick.project.ProjectLanguage;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/detect")
public class DetectorController {

    private final LanguageDetector languageDetector;
    private final DockerfileGenerator dockerfileGenerator;

    public DetectorController(LanguageDetector languageDetector, DockerfileGenerator dockerfileGenerator) {
        this.languageDetector = languageDetector;
        this.dockerfileGenerator = dockerfileGenerator;
    }

    @PostMapping
    public DetectResponse detect(@RequestBody DetectRequest request) {
        Path sourcePath = Paths.get(request.sourcePath()).toAbsolutePath().normalize();
        if (!java.nio.file.Files.isDirectory(sourcePath)) {
            throw ApiException.badRequest("sourcePath '" + sourcePath + "' is not an existing directory");
        }
        ProjectLanguage language = languageDetector.detect(sourcePath);
        int port = language.defaultPort();
        return new DetectResponse(
                language.slug(),
                languageDetector.detectMarkers(sourcePath),
                port,
                dockerfileGenerator.generate(language, port));
    }
}
