package io.hybrick.project;

import static org.assertj.core.api.Assertions.assertThat;

import io.hybrick.common.config.ApiException;
import io.hybrick.project.config.ProjectLanguage;
import org.junit.jupiter.api.Test;

class ProjectLanguageTest {

    @Test
    void parsesKnownSlugs() {
        assertThat(ProjectLanguage.fromSlug("node")).isEqualTo(ProjectLanguage.NODE);
        assertThat(ProjectLanguage.fromSlug("PYTHON")).isEqualTo(ProjectLanguage.PYTHON);
        assertThat(ProjectLanguage.fromSlug(" go ")).isEqualTo(ProjectLanguage.GO);
    }

    @Test
    void rejectsUnknownLanguages() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ProjectLanguage.fromSlug("cobol"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Unsupported language");
    }

    @Test
    void nullBecomesUnknown() {
        assertThat(ProjectLanguage.fromSlug(null)).isEqualTo(ProjectLanguage.UNKNOWN);
    }

    @Test
    void exposesTheExpectedDefaultPorts() {
        assertThat(ProjectLanguage.NODE.defaultPort()).isEqualTo(3000);
        assertThat(ProjectLanguage.PYTHON.defaultPort()).isEqualTo(8000);
        assertThat(ProjectLanguage.GO.defaultPort()).isEqualTo(8080);
        assertThat(ProjectLanguage.JAVA.defaultPort()).isEqualTo(8080);
        assertThat(ProjectLanguage.RUBY.defaultPort()).isEqualTo(3000);
        assertThat(ProjectLanguage.PHP.defaultPort()).isEqualTo(80);
        assertThat(ProjectLanguage.RUST.defaultPort()).isEqualTo(8080);
        assertThat(ProjectLanguage.STATIC.defaultPort()).isEqualTo(80);
    }
}
