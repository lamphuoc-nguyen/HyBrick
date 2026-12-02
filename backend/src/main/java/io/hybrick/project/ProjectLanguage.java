package io.hybrick.project;

import io.hybrick.common.ApiException;

/**
 * Languages HyBrick knows how to detect and build.
 *
 * <p>{@link #UNKNOWN} is used when the detector cannot classify a source tree; a project with an
 * unknown language must ship its own Dockerfile.
 */
public enum ProjectLanguage {

    NODE("node", 3000),
    PYTHON("python", 8000),
    GO("go", 8080),
    JAVA("java", 8080),
    RUBY("ruby", 3000),
    PHP("php", 80),
    RUST("rust", 8080),
    STATIC("static", 80),
    UNKNOWN("unknown", 8080);

    private final String slug;
    private final int defaultPort;

    ProjectLanguage(String slug, int defaultPort) {
        this.slug = slug;
        this.defaultPort = defaultPort;
    }

    public String slug() {
        return slug;
    }

    /** Container port used when the request does not specify one. */
    public int defaultPort() {
        return defaultPort;
    }

    public static ProjectLanguage fromSlug(String value) {
        if (value == null) {
            return UNKNOWN;
        }
        String needle = value.trim().toLowerCase();
        for (ProjectLanguage language : values()) {
            if (language.slug.equals(needle)) {
                return language;
            }
        }
        throw ApiException.badRequest("Unsupported language '" + value + "'");
    }
}
