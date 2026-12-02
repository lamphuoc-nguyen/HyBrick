package io.hybrick.project;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A deployable application managed by HyBrick.
 *
 * <p>The {@code slug} is the stable, URL-safe identifier used by the reverse proxy and by tunnel
 * hostnames; it is unique across the installation.
 */
@Entity
@Table(name = "projects")
public class Project {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "slug", nullable = false, unique = true, length = 80)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(name = "language", nullable = false, length = 20)
    private ProjectLanguage language;

    /** Container port the application listens on. */
    @Column(name = "port", nullable = false)
    private int port;

    /** Absolute path on the host where the application source lives. */
    @Column(name = "source_path", nullable = false, length = 1024)
    private String sourcePath;

    /** Optional Dockerfile override; when absent the detector generates one. */
    @Column(name = "dockerfile_path", length = 1024)
    private String dockerfilePath;

    @Embedded
    private ResourceLimits resources;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Project() {
    }

    public Project(String name, String slug, ProjectLanguage language, int port, String sourcePath,
                   String dockerfilePath, ResourceLimits resources) {
        this.id = UUID.randomUUID().toString();
        this.name = name;
        this.slug = slug;
        this.language = language;
        this.port = port;
        this.sourcePath = sourcePath;
        this.dockerfilePath = dockerfilePath;
        this.resources = resources == null ? ResourceLimits.defaults() : resources;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
        this.touch();
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
        this.touch();
    }

    public ProjectLanguage getLanguage() {
        return language;
    }

    public void setLanguage(ProjectLanguage language) {
        this.language = language;
        this.touch();
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
        this.touch();
    }

    public String getSourcePath() {
        return sourcePath;
    }

    public void setSourcePath(String sourcePath) {
        this.sourcePath = sourcePath;
        this.touch();
    }

    public String getDockerfilePath() {
        return dockerfilePath;
    }

    public void setDockerfilePath(String dockerfilePath) {
        this.dockerfilePath = dockerfilePath;
        this.touch();
    }

    public ResourceLimits getResources() {
        return resources;
    }

    public void setResources(ResourceLimits resources) {
        this.resources = resources;
        this.touch();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }
}
