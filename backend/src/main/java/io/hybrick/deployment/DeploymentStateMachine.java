package io.hybrick.deployment;

import io.hybrick.common.ApiException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Declares the legal state transitions of a deployment.
 *
 * <p>Keeping the rules in one place makes the lifecycle auditable and lets both the API and the
 * worker reject illegal moves instead of corrupting the deployment record.
 */
@Component
public class DeploymentStateMachine {

    private final Map<DeploymentState, Set<DeploymentState>> transitions = new EnumMap<>(DeploymentState.class);

    public DeploymentStateMachine() {
        transitions.put(DeploymentState.PENDING,
                EnumSet.of(DeploymentState.QUEUED, DeploymentState.FAILED));
        transitions.put(DeploymentState.QUEUED,
                EnumSet.of(DeploymentState.BUILDING, DeploymentState.FAILED));
        transitions.put(DeploymentState.BUILDING,
                EnumSet.of(DeploymentState.DEPLOYING, DeploymentState.FAILED));
        transitions.put(DeploymentState.DEPLOYING,
                EnumSet.of(DeploymentState.RUNNING, DeploymentState.FAILED));
        transitions.put(DeploymentState.RUNNING,
                EnumSet.of(DeploymentState.STOPPED, DeploymentState.FAILED));
        transitions.put(DeploymentState.STOPPED, EnumSet.noneOf(DeploymentState.class));
        transitions.put(DeploymentState.FAILED, EnumSet.noneOf(DeploymentState.class));
    }

    /**
     * Checks whether a transition is allowed.
     *
     * @param from current state
     * @param to   target state
     * @return {@code true} when the transition is legal
     */
    public boolean canTransition(DeploymentState from, DeploymentState to) {
        return transitions.getOrDefault(from, Set.of()).contains(to);
    }

    /**
     * Validates a transition.
     *
     * @param from current state
     * @param to   target state
     * @throws ApiException when the transition is not allowed
     */
    public void requireTransition(DeploymentState from, DeploymentState to) {
        if (!canTransition(from, to)) {
            throw ApiException.conflict(
                    "Illegal deployment transition " + from + " -> " + to);
        }
    }

    /** Returns the states reachable from the given state. */
    public Set<DeploymentState> nextStates(DeploymentState from) {
        return Set.copyOf(transitions.getOrDefault(from, Set.of()));
    }
}
