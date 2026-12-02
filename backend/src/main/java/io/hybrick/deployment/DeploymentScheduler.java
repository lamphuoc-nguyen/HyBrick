package io.hybrick.deployment;

import org.springframework.scheduling.annotation.Scheduled;

/**
 * Triggers the deployment worker on a fixed interval.
 *
 * <p>Kept separate from {@link DeploymentWorker} so the polling cadence can be tuned (or disabled
 * for tests) without touching the lifecycle logic.
 */
@org.springframework.stereotype.Component
public class DeploymentScheduler {

    private final DeploymentWorker deploymentWorker;

    public DeploymentScheduler(DeploymentWorker deploymentWorker) {
        this.deploymentWorker = deploymentWorker;
    }

    @Scheduled(fixedDelayString = "${hybrick.worker.poll-interval-ms:2000}")
    public void poll() {
        deploymentWorker.processNext();
    }
}
