package io.hybrick.deployment.entity;

import io.hybrick.deployment.config.DeploymentState;

/**
 * Status of a deployment row in the database.
 *
 * <p>Values match the {@code deployments.status} column constraint in {@code V1__init_schema.sql}:
 * {@code QUEUED | CLONING | PACKAGING_AND_BUILDING | STARTING | HEALTH_CHECKING | RUNNING |
 * FAILED | CANCELLED}. This is distinct from the in-memory {@link DeploymentState} used by the
 * deployment worker state machine.
 */
public enum DeploymentStatus {

    QUEUED,
    CLONING,
    PACKAGING_AND_BUILDING,
    STARTING,
    HEALTH_CHECKING,
    RUNNING,
    FAILED,
    CANCELLED;

    /**
     * Whether this is a terminal state from which no further progress is expected.
     */
    public boolean isTerminal() {
        return this == RUNNING || this == FAILED || this == CANCELLED;
    }
}
