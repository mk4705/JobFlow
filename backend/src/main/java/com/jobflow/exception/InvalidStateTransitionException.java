package com.jobflow.exception;

/**
 * Thrown when an execution status transition is not permitted by the lifecycle state machine.
 */
public class InvalidStateTransitionException extends RuntimeException {
    public InvalidStateTransitionException(String message) {
        super(message);
    }
}
