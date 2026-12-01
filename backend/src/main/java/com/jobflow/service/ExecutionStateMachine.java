package com.jobflow.service;

import com.jobflow.exception.InvalidStateTransitionException;
import com.jobflow.model.ExecutionStatus;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Validates all execution lifecycle state transitions to keep status updates consistent.
 */
@Component
public class ExecutionStateMachine {

    private static final Map<ExecutionStatus, Set<ExecutionStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(ExecutionStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(
                ExecutionStatus.SCHEDULED,
                EnumSet.of(ExecutionStatus.PENDING, ExecutionStatus.RUNNING, ExecutionStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(
                ExecutionStatus.PENDING,
                EnumSet.of(ExecutionStatus.RUNNING, ExecutionStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(
                ExecutionStatus.RETRY_WAIT,
                EnumSet.of(ExecutionStatus.RUNNING, ExecutionStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(
                ExecutionStatus.RUNNING,
                EnumSet.of(ExecutionStatus.SUCCESS, ExecutionStatus.RETRY_WAIT, ExecutionStatus.DEAD_LETTER));
        ALLOWED_TRANSITIONS.put(
                ExecutionStatus.DEAD_LETTER,
                EnumSet.of(ExecutionStatus.PENDING));
        ALLOWED_TRANSITIONS.put(ExecutionStatus.SUCCESS, EnumSet.noneOf(ExecutionStatus.class));
        ALLOWED_TRANSITIONS.put(ExecutionStatus.CANCELLED, EnumSet.noneOf(ExecutionStatus.class));
    }

    public boolean canTransition(ExecutionStatus from, ExecutionStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(from, EnumSet.noneOf(ExecutionStatus.class)).contains(to);
    }

    public void validateTransition(ExecutionStatus from, ExecutionStatus to) {
        if (!canTransition(from, to)) {
            throw new InvalidStateTransitionException(
                    "Invalid execution status transition from " + from + " to " + to);
        }
    }
}
