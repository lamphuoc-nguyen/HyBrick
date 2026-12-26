package io.hybrick.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.hybrick.common.config.ApiException;
import io.hybrick.deployment.config.DeploymentState;
import io.hybrick.deployment.config.DeploymentStateMachine;
import org.junit.jupiter.api.Test;

class DeploymentStateMachineTest {

    private final DeploymentStateMachine machine = new DeploymentStateMachine();

    @Test
    void allowsTheHappyPath() {
        assertThat(machine.canTransition(DeploymentState.PENDING, DeploymentState.QUEUED)).isTrue();
        assertThat(machine.canTransition(DeploymentState.QUEUED, DeploymentState.BUILDING)).isTrue();
        assertThat(machine.canTransition(DeploymentState.BUILDING, DeploymentState.DEPLOYING)).isTrue();
        assertThat(machine.canTransition(DeploymentState.DEPLOYING, DeploymentState.RUNNING)).isTrue();
        assertThat(machine.canTransition(DeploymentState.RUNNING, DeploymentState.STOPPED)).isTrue();
    }

    @Test
    void allowsFailureFromEveryNonTerminalState() {
        assertThat(machine.canTransition(DeploymentState.PENDING, DeploymentState.FAILED)).isTrue();
        assertThat(machine.canTransition(DeploymentState.QUEUED, DeploymentState.FAILED)).isTrue();
        assertThat(machine.canTransition(DeploymentState.BUILDING, DeploymentState.FAILED)).isTrue();
        assertThat(machine.canTransition(DeploymentState.DEPLOYING, DeploymentState.FAILED)).isTrue();
        assertThat(machine.canTransition(DeploymentState.RUNNING, DeploymentState.FAILED)).isTrue();
    }

    @Test
    void rejectsSkippingStates() {
        assertThat(machine.canTransition(DeploymentState.PENDING, DeploymentState.RUNNING)).isFalse();
        assertThat(machine.canTransition(DeploymentState.QUEUED, DeploymentState.RUNNING)).isFalse();
        assertThat(machine.canTransition(DeploymentState.BUILDING, DeploymentState.RUNNING)).isFalse();
    }

    @Test
    void terminalStatesAreFinal() {
        assertThat(machine.canTransition(DeploymentState.STOPPED, DeploymentState.RUNNING)).isFalse();
        assertThat(machine.canTransition(DeploymentState.FAILED, DeploymentState.QUEUED)).isFalse();
        assertThat(DeploymentState.STOPPED.isTerminal()).isTrue();
        assertThat(DeploymentState.FAILED.isTerminal()).isTrue();
        assertThat(DeploymentState.RUNNING.isTerminal()).isFalse();
    }

    @Test
    void rejectsSelfTransitions() {
        assertThat(machine.canTransition(DeploymentState.RUNNING, DeploymentState.RUNNING)).isFalse();
    }

    @Test
    void requireTransitionThrowsOnIllegalMoves() {
        assertThatThrownBy(() -> machine.requireTransition(DeploymentState.STOPPED,
                DeploymentState.RUNNING))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Illegal deployment transition");
    }
}
