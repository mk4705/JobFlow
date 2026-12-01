package com.jobflow.retry;

/**
 * Thrown for permanent or unsafe-to-auto-retry failures (e.g. allowlist violations, HTTP 4xx,
 * or ambiguous post-send SMTP timeouts where auto-retry could cause duplicate emails).
 */
public class NonRetryableJobException extends RuntimeException {
    public NonRetryableJobException(String message) {
        super(message);
    }

    public NonRetryableJobException(String message, Throwable cause) {
        super(message, cause);
    }
}
