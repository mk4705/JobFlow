package com.jobflow.retry;

/**
 * Thrown for transient failures (network timeouts, 5xx responses, demo simulated failures)
 * that may succeed on a later retry attempt.
 */
public class RetryableJobException extends RuntimeException {
    public RetryableJobException(String message) {
        super(message);
    }

    public RetryableJobException(String message, Throwable cause) {
        super(message, cause);
    }
}
