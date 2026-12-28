package io.hybrick.project.config;

import io.hybrick.common.config.ApiException;

/**
 * Detected programming language / stack of a project source.
 *
 * <p>Each language carries a default container port used when the project does not specify one. The
 * enum is matched against user-provided slugs in a case-insensitive, whitespace-tolerant way.
 */
public enum ProjectLanguage {

    NODE(3000),
    PYTHON(8000),
    GO(8080),
    JAVA(8080),
    RUBY(3000),
    PHP(80),
    RUST(8080),
    STATIC(80),
    UNKNOWN(8080);

    private final int defaultPort;

    ProjectLanguage(int defaultPort) {
        this.defaultPort = defaultPort;
    }

    /**
     * Returns the default HTTP port the container for this language listens on.
     */
    public int defaultPort() {
        return defaultPort;
    }

    /**
     * Parses a user-supplied language slug into a {@link ProjectLanguage}.
     *
     * <p>Matching is case-insensitive and ignores surrounding whitespace. {@code null} resolves to
     * {@link #UNKNOWN}. Any other unrecognised slug throws {@link ApiException}.
     *
     * @param slug the raw slug from user input, may be {@code null}
     * @never null; returns {@link #UNKNOWN} for a {@code null} input
     */
    public static ProjectLanguage fromSlug(String slug) {
        if (slug == null) {
            return UNKNOWN;
        }
        String normalized = slug.trim().toUpperCase();
        for (ProjectLanguage language : values()) {
            if (language.name().equals(normalized)) {
                return language;
            }
        }
        throw new ApiException("Unsupported language: " + slug);
    }
}
