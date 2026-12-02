package io.hybrick.deployment;

/**
 * Lifecycle states of a deployment.
 *
 * <p>The legal transitions are declared in {@link DeploymentStateMachine}. A deployment that
 * reaches {@link #STOPPED} or {@link #FAILED} is terminal.
 */
public enum DeploymentState {

    /** Accepted by the API but not yet handed to the worker. */
    PENDING,

    /** Sitting in the worker queue, waiting for a free worker slot. */
    QUEUED,

    /** The Docker image is being built. */
    BUILDING,

    /** The image was built and the container is being created and started. */
    DEPLOYING,

    /** The container is running and reachable. */
    RUNNING,

    /** The deployment was stopped on request. */
    STOPPED,

    /** The deployment failed at some point in the lifecycle. */
    FAILED;

    public boolean isTerminal() {
        return this == STOPPED || this == FAILED;
    }
}
