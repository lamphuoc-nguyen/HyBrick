package io.hybrick.deployment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A single attempt to run a project.
 *
 * <p>Each deployment owns its own image tag and container, which is what makes rolling updates
 * possible: the previous deployment keeps running until the new one reaches
 * {@link DeploymentState#RUNNING}.
 */
@Entity
@Table(name = "deployments")
public class Deployment {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @Column(name = "project_id", nullable = false, length = 36)
    private String projectId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 20)
    private DeploymentState state;

    @Column(name = "image_tag", length = 255)
    private String imageTag;

    @Column(name = "container_id", length = 128)
    private String containerId;

    @Column(name = "container_name", length = 128)
    private String containerName;

    /** Host port the container is published on. */
    @Column(name = "host_port")
    private Integer hostPort;

    @Column(name = "error_message", length = 4096)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "stopped_at")
    private Instant stoppedAt;

    protected Deployment() {
    }

    public Deployment(String projectId) {
        this.id = UUID.randomUUID().toString();
        this.projectId = projectId;
        this.state = DeploymentState.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public String getId() {
        return id;
    }

    public String getProjectId() {
        return projectId;
    }

    public DeploymentState getState() {
        return state;
    }

    public void setState(DeploymentState state) {
        this.state = state;
        this.updatedAt = Instant.now();
        if (state == DeploymentState.RUNNING) {
            this.startedAt = Instant.now();
        }
        if (state.isTerminal()) {
            this.stoppedAt = Instant.now();
        }
    }

    public String getImageTag() {
        return imageTag;
    }

    public void setImageTag(String imageTag) {
        this.imageTag = imageTag;
        this.updatedAt = Instant.now();
    }

    public String getContainerId() {
        return containerId;
    }

    public void setContainerId(String containerId) {
        this.containerId = containerId;
        this.updatedAt = Instant.now();
    }

    public String getContainerName() {
        return containerName;
    }

    public void setContainerName(String containerName) {
        this.containerName = containerName;
        this.updatedAt = Instant.now();
    }

    public Integer getHostPort() {
        return hostPort;
    }

    public void setHostPort(Integer hostPort) {
        this.hostPort = hostPort;
        this.updatedAt = Instant.now();
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
        this.updatedAt = Instant.now();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getStoppedAt() {
        return stoppedAt;
    }
}
