package io.hybrick.project.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

/**
 * A user project: a named, slugged deployment target with its source and resource limits.
 *
 * <p>Entities are mutable so that Spring Data JPA and Hibernate can manage dirty tracking and
 * cascades. The {@code slug} is unique and doubles as the public route key.
 */
@Entity
@Table(name = "projects")
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 120, unique = true)
    private String slug;

    @Column(name = "source_path", nullable = false)
    private String sourcePath;

    @Column(name = "container_port", nullable = false)
    private Integer containerPort;

    @Column(name = "cpu_cores", nullable = false)
    private Double cpuCores;

    @Column(name = "memory_limit_mb", nullable = false)
    private Integer memoryLimitMb;

    protected Project() {
    }

    public Project(String name, String slug, String sourcePath, Integer containerPort,
                   Double cpuCores, Integer memoryLimitMb) {
        this.name = name;
        this.slug = slug;
        this.sourcePath = sourcePath;
        this.containerPort = containerPort;
        this.cpuCores = cpuCores;
        this.memoryLimitMb = memoryLimitMb;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getSourcePath() {
        return sourcePath;
    }

    public void setSourcePath(String sourcePath) {
        this.sourcePath = sourcePath;
    }

    public Integer getContainerPort() {
        return containerPort;
    }

    public void setContainerPort(Integer containerPort) {
        this.containerPort = containerPort;
    }

    public Double getCpuCores() {
        return cpuCores;
    }

    public void setCpuCores(Double cpuCores) {
        this.cpuCores = cpuCores;
    }

    public Integer getMemoryLimitMb() {
        return memoryLimitMb;
    }

    public void setMemoryLimitMb(Integer memoryLimitMb) {
        this.memoryLimitMb = memoryLimitMb;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Project project)) {
            return false;
        }
        return Objects.equals(id, project.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
