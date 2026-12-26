package io.hybrick.deployment;

import io.hybrick.common.ApiException;

/**
 * Lifecycle state of a deployment.
 *
 * <p>States form a strict progression: {@code PENDING -> QUEUED -> BUILDING -> DEPLOYING -> RUNNING}
 * with {@code FAILED} reachable from any non-terminal state and {@code STOPPED} reachable from
 * {@code RUNNING}. {@code STOPPED} and {@code FAILED} are terminal.
 */
public enum DeploymentState {

    PENDING(false),
    QUEUED(false),
    BUILDING(false),
    DEPLOYING(false),
    RUNNING(false),
    STOPPED(true),
    FAILED(true);

    private final boolean terminal;

    DeploymentState(boolean terminal) {
        this.terminal = terminal;
    }

    /**
     * Whether this is a terminal state from which no further transitions are possible.
     */
    public boolean isTerminal() {
        return terminal;
    }
}
