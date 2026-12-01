package com.jobflow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobflow.exception.InvalidStateTransitionException;
import com.jobflow.model.ExecutionStatus;
import org.junit.jupiter.api.Test;

class ExecutionStateMachineTest {

    private final ExecutionStateMachine stateMachine = new ExecutionStateMachine();

    @Test
    void allowsExpectedLifecycleTransitions() {
        assertThat(stateMachine.canTransition(ExecutionStatus.SCHEDULED, ExecutionStatus.PENDING)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.SCHEDULED, ExecutionStatus.CANCELLED)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.PENDING, ExecutionStatus.RUNNING)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.PENDING, ExecutionStatus.CANCELLED)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.RUNNING, ExecutionStatus.RETRY_WAIT)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.RUNNING, ExecutionStatus.SUCCESS)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.RUNNING, ExecutionStatus.DEAD_LETTER)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.RETRY_WAIT, ExecutionStatus.RUNNING)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.RETRY_WAIT, ExecutionStatus.CANCELLED)).isTrue();
        assertThat(stateMachine.canTransition(ExecutionStatus.DEAD_LETTER, ExecutionStatus.PENDING)).isTrue();
    }

    @Test
    void rejectsInvalidOrTerminalTransitions() {
        assertThat(stateMachine.canTransition(ExecutionStatus.SUCCESS, ExecutionStatus.PENDING)).isFalse();
        assertThat(stateMachine.canTransition(ExecutionStatus.CANCELLED, ExecutionStatus.PENDING)).isFalse();
        assertThat(stateMachine.canTransition(ExecutionStatus.RUNNING, ExecutionStatus.CANCELLED)).isFalse();
        assertThat(stateMachine.canTransition(ExecutionStatus.PENDING, ExecutionStatus.DEAD_LETTER)).isFalse();

        assertThatThrownBy(() -> stateMachine.validateTransition(ExecutionStatus.SUCCESS, ExecutionStatus.PENDING))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> stateMachine.validateTransition(ExecutionStatus.RUNNING, ExecutionStatus.CANCELLED))
                .isInstanceOf(InvalidStateTransitionException.class);
    }
}
