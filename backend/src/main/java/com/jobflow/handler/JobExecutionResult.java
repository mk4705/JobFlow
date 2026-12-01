package com.jobflow.handler;

/**
 * Result returned by a {@link JobHandler} after executing a job attempt.
 */
public record JobExecutionResult(String summary) {
}
