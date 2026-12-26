package io.hybrick.deployment.config;

import io.hybrick.deployment.entity.Deployment;

/**
 * Public representation of a deployment returned by the REST API.
 *
 * <p>Immutable record; Jackson serialises all components so the API response matches the fields
 * consumers expect.
 */
public record DeploymentResponse(
        String id,
        String projectId,
        String versionTag,
        String detectedStack,
        String imageTag,
        String imageId,
        String containerId,
        Integer assignedPort,
        String status,
        String buildLogPath,
        String errorSummary,
        String startedAt,
        String finishedAt,
        String createdAt
) {

    public DeploymentResponse(Deployment deployment) {
        this(
                deployment.getId() != null ? deployment.getId().toString() : null,
                deployment.getProject() != null && deployment.getProject().getId() != null
                        ? deployment.getProject().getId().toString()
                        : null,
                deployment.getVersionTag(),
                deployment.getDetectedStack(),
                deployment.getImageTag(),
                deployment.getImageId(),
                deployment.getContainerId(),
                deployment.getAssignedPort(),
                deployment.getStatus(),
                deployment.getBuildLogPath(),
                deployment.getErrorSummary(),
                deployment.getStartedAt() != null ? deployment.getStartedAt().toString() : null,
                deployment.getFinishedAt() != null ? deployment.getFinishedAt().toString() : null,
                deployment.getCreatedAt() != null ? deployment.getCreatedAt().toString() : null
        );
    }
}
