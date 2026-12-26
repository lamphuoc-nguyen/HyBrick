package io.hybrick.deployment.service;

import io.hybrick.deployment.Deployment;
import io.hybrick.deployment.DeploymentStatus;

/**
 * Orchestrates the deployment lifecycle: build image, run container, and transition states.
 *
 * <p>Service layer used by the deployment worker. It owns the state machine transitions
 * ({@code QUEUED -> PACKAGING_AND_BUILDING -> STARTING -> HEALTH_CHECKING -> RUNNING}) and
 * delegates Docker operations to {@link DockerService}.
 */
public interface DeploymentOrchestrationService {

    /**
     * Processes a claimed deployment through the full lifecycle.
     *
     * @param deployment the deployment to process (must already be claimed/locked)
     */
    void process(Deployment deployment);
}
