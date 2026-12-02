package io.hybrick.deployment;

import java.time.Instant;

/**
 * API representation of a deployment.
 *
 * @param id            deployment identifier
 * @param projectId     owning project
 * @param state         current lifecycle state
 * @param imageTag      built image tag, once known
 * @param containerId   Docker container id, once known
 * @param containerName Docker container name, once known
 * @param hostPort      published host port, once known
 * @param errorMessage  failure detail when the state is {@code FAILED}
 * @param createdAt     creation timestamp
 * @param updatedAt     last modification timestamp
 * @param startedAt     timestamp the container reached the running state
 * @param stoppedAt     timestamp the deployment reached a terminal state
 */
public record DeploymentResponse(
        String id,
        String projectId,
        String state,
        String imageTag,
        String containerId,
        String containerName,
        Integer hostPort,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt,
        Instant startedAt,
        Instant stoppedAt) {

    public static DeploymentResponse from(Deployment deployment) {
        return new DeploymentResponse(
                deployment.getId(),
                deployment.getProjectId(),
                deployment.getState().name(),
                deployment.getImageTag(),
                deployment.getContainerId(),
                deployment.getContainerName(),
                deployment.getHostPort(),
                deployment.getErrorMessage(),
                deployment.getCreatedAt(),
                deployment.getUpdatedAt(),
                deployment.getStartedAt(),
                deployment.getStoppedAt());
    }
}
