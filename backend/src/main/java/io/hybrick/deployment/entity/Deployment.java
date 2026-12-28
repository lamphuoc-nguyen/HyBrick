package io.hybrick.deployment.entity;

import io.hybrick.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A single deployment of a project: the record of building and running one version of a project
 * in a container.
 *
 * <p>The entity maps to the {@code deployments} table owned by Flyway migration {@code V1}.
 * Status values follow the {@link DeploymentStatus} enum, which matches the column's CHECK
 * constraint. Timestamps are managed by the application; createdAt is set at construction.
 */
@Entity
@Table(name = "deployments")
public class Deployment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "version_tag", nullable = false, length = 64)
    private String versionTag;

    @Column(name = "detected_stack", length = 64)
    private String detectedStack;

    @Column(name = "image_tag", length = 255)
    private String imageTag;

    @Column(name = "image_id", length = 128)
    private String imageId;

    @Column(name = "container_id", length = 128)
    private String containerId;

    @Column(name = "assigned_port")
    private Integer assignedPort;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "build_log_path")
    private String buildLogPath;

    @Column(name = "error_summary", length = 1024)
    private String errorSummary;

    @Column(name = "raw_error_log", columnDefinition = "TEXT")
    private String rawErrorLog;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Deployment() {
        this.createdAt = Instant.now();
    }

    public Deployment(Project project, String versionTag) {
        this();
        this.project = project;
        this.versionTag = versionTag;
        this.status = DeploymentStatus.QUEUED.name();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Project getProject() {
        return project;
    }

    public void setProject(Project project) {
        this.project = project;
    }

    public String getVersionTag() {
        return versionTag;
    }

    public void setVersionTag(String versionTag) {
        this.versionTag = versionTag;
    }

    public String getDetectedStack() {
        return detectedStack;
    }

    public void setDetectedStack(String detectedStack) {
        this.detectedStack = detectedStack;
    }

    public String getImageTag() {
        return imageTag;
    }

    public void setImageTag(String imageTag) {
        this.imageTag = imageTag;
    }

    public String getImageId() {
        return imageId;
    }

    public void setImageId(String imageId) {
        this.imageId = imageId;
    }

    public String getContainerId() {
        return containerId;
    }

    public void setContainerId(String containerId) {
        this.containerId = containerId;
    }

    public Integer getAssignedPort() {
        return assignedPort;
    }

    public void setAssignedPort(Integer assignedPort) {
        this.assignedPort = assignedPort;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public DeploymentStatus getStatusEnum() {
        return status == null ? null : DeploymentStatus.valueOf(status);
    }

    public void setStatusEnum(DeploymentStatus status) {
        this.status = status == null ? null : status.name();
    }

    public String getBuildLogPath() {
        return buildLogPath;
    }

    public void setBuildLogPath(String buildLogPath) {
        this.buildLogPath = buildLogPath;
    }

    public String getErrorSummary() {
        return errorSummary;
    }

    public void setErrorSummary(String errorSummary) {
        this.errorSummary = errorSummary;
    }

    public String getRawErrorLog() {
        return rawErrorLog;
    }

    public void setRawErrorLog(String rawErrorLog) {
        this.rawErrorLog = rawErrorLog;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Deployment deployment)) {
            return false;
        }
        return Objects.equals(id, deployment.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
