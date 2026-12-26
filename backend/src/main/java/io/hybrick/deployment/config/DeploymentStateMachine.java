package io.hybrick.deployment.config;

import io.hybrick.common.config.ApiException;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Guards the allowed deployment state transitions.
 *
 * <p>Transitions follow the happy path {@code PENDING -> QUEUED -> BUILDING -> DEPLOYING -> RUNNING}
 * with {@code FAILED} reachable from every non-terminal state and {@code STOPPED} reachable from
 * {@code RUNNING}. Terminal states are final and self-transitions are rejected.
 */
public class DeploymentStateMachine {

    private static final Map<DeploymentState, Set<DeploymentState>> ALLOWED = new EnumMap<>(DeploymentState.class);

    static {
        ALLOWED.put(DeploymentState.PENDING, Set.of(DeploymentState.QUEUED, DeploymentState.FAILED));
        ALLOWED.put(DeploymentState.QUEUED, Set.of(DeploymentState.BUILDING, DeploymentState.FAILED));
        ALLOWED.put(DeploymentState.BUILDING, Set.of(DeploymentState.DEPLOYING, DeploymentState.FAILED));
        ALLOWED.put(DeploymentState.DEPLOYING, Set.of(DeploymentState.RUNNING, DeploymentState.FAILED));
        ALLOWED.put(DeploymentState.RUNNING, Set.of(DeploymentState.STOPPED, DeploymentState.FAILED));
        ALLOWED.put(DeploymentState.STOPPED, Set.of());
        ALLOWED.put(DeploymentState.FAILED, Set.of());
    }

    /**
     * Whether a transition from {@code from} to {@code to} is permitted.
     */
    public boolean canTransition(DeploymentState from, DeploymentState to) {
        if (from.isTerminal()) {
            return false;
        }
        return ALLOWED.get(from).contains(to);
    }

    /**
     * Requires that a transition from {@code from} to {@code to} is permitted, throwing
     * {@link ApiException} otherwise.
     *
     * @throws ApiException if the transition is illegal, with a message containing
     *                      "Illegal deployment transition"
     */
    public void requireTransition(DeploymentState from, DeploymentState to) {
        if (!canTransition(from, to)) {
            throw new ApiException("Illegal deployment transition from " + from + " to " + to);
        }
    }
}
