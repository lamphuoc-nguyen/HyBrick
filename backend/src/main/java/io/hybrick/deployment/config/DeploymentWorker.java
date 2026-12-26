package io.hybrick.deployment.config;

import io.hybrick.deployment.entity.Deployment;
import io.hybrick.deployment.repository.DeploymentRepository;
import io.hybrick.deployment.service.DeploymentOrchestrationService;
import java.util.Objects;
import java.util.Optional;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Background worker that polls the database for queued deployments and drives them through the
 * build/deploy/run lifecycle.
 *
 * <p>The worker runs in the same JVM as the control plane (single-host design). It claims a
 * deployment row with a pessimistic write lock so only one worker instance processes a deployment
 * at a time, then delegates the lifecycle to {@link DeploymentOrchestrationService}.
 */
@Component
public class DeploymentWorker {

    private final DeploymentRepository deployments;
    private final DeploymentOrchestrationService orchestrationService;

    /**
     * Creates the worker.
     *
     * @param deployments          deployment repository
     * @param orchestrationService deployment lifecycle orchestration service
     */
    public DeploymentWorker(DeploymentRepository deployments,
                            DeploymentOrchestrationService orchestrationService) {
        this.deployments = Objects.requireNonNull(deployments);
        this.orchestrationService = Objects.requireNonNull(orchestrationService);
    }

    /**
     * Polls for queued deployments and processes the oldest one.
     *
     * <p>Runs on a fixed delay equal to {@code hybrick.worker.poll-interval-ms} (default 2000ms),
     * with an initial 5-second delay to let the application start up first.
     */
    @Scheduled(fixedDelayString = "${hybrick.worker.poll-interval-ms:2000}",
            initialDelayString = "${hybrick.worker.initial-delay-ms:5000}")
    @Transactional
    public void processQueuedDeployments() {
        Optional<Deployment> optional = deployments.findOneQueuedForProcessing();
        optional.ifPresent(orchestrationService::process);
    }
}
