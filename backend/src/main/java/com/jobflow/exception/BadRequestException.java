package com.jobflow.exception;

/**
 * Thrown when an API request has invalid business inputs.
 */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
