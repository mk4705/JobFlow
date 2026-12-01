package com.jobflow.model;

/**
 * Lifecycle states for a single job execution.
 */
public enum ExecutionStatus {
    SCHEDULED,
    PENDING,
    RUNNING,
    RETRY_WAIT,
    SUCCESS,
    DEAD_LETTER,
    CANCELLED;

    public boolean isTerminal() {
        return this == SUCCESS || this == DEAD_LETTER || this == CANCELLED;
    }
}
