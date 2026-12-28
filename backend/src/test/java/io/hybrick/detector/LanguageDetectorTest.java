package io.hybrick.detector;

import static org.assertj.core.api.Assertions.assertThat;

import io.hybrick.detector.config.LanguageDetector;
import io.hybrick.project.config.ProjectLanguage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LanguageDetectorTest {

    private final LanguageDetector detector = new LanguageDetector();

    @TempDir
    Path tempDir;

    @Test
    void detectsNodeFromPackageJson() throws IOException {
        Files.writeString(tempDir.resolve("package.json"), "{}");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.NODE);
    }

    @Test
    void detectsPythonFromRequirementsTxt() throws IOException {
        Files.writeString(tempDir.resolve("requirements.txt"), "flask\n");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.PYTHON);
    }

    @Test
    void detectsGoFromGoMod() throws IOException {
        Files.writeString(tempDir.resolve("go.mod"), "module example\n");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.GO);
    }

    @Test
    void detectsJavaFromPomXml() throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), "<project/>");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.JAVA);
    }

    @Test
    void detectsRubyFromGemfile() throws IOException {
        Files.writeString(tempDir.resolve("Gemfile"), "source 'https://rubygems.org'\n");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.RUBY);
    }

    @Test
    void detectsPhpFromComposerJson() throws IOException {
        Files.writeString(tempDir.resolve("composer.json"), "{}");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.PHP);
    }

    @Test
    void detectsRustFromCargoToml() throws IOException {
        Files.writeString(tempDir.resolve("Cargo.toml"), "[package]\nname='app'\n");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.RUST);
    }

    @Test
    void detectsStaticSitesFromIndexHtml() throws IOException {
        Files.writeString(tempDir.resolve("index.html"), "<html></html>");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.STATIC);
    }

    @Test
    void returnsUnknownWhenNoMarkerMatches() {
        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.UNKNOWN);
    }

    @Test
    void returnsUnknownForAMissingDirectory() {
        assertThat(detector.detect(tempDir.resolve("does-not-exist")))
                .isEqualTo(ProjectLanguage.UNKNOWN);
    }

    @Test
    void reportsTheMarkersItFound() throws IOException {
        Files.writeString(tempDir.resolve("package.json"), "{}");
        Files.writeString(tempDir.resolve("requirements.txt"), "flask\n");

        assertThat(detector.detectMarkers(tempDir))
                .containsExactlyInAnyOrder("package.json", "requirements.txt");
    }

    @Test
    void nodeTakesPrecedenceOverOtherMarkers() throws IOException {
        Files.writeString(tempDir.resolve("package.json"), "{}");
        Files.writeString(tempDir.resolve("requirements.txt"), "flask\n");

        assertThat(detector.detect(tempDir)).isEqualTo(ProjectLanguage.NODE);
    }
}
