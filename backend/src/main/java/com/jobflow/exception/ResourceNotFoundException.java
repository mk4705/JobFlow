package com.jobflow.exception;

/**
 * Thrown when a requested entity (job, execution, artifact, user) does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
