package com.jobflow.worker;

import java.time.Instant;

/**
 * Snapshot of a job execution atomically claimed by a worker using {@code FOR UPDATE SKIP LOCKED}.
 */
public record ClaimedExecution(
        Long executionId,
        Long jobId,
        Long attemptId,
        int attemptNumber,
        int attemptOffset,
        int maxRetries,
        int retryDelaySeconds,
        Instant attemptStartedAt
) {
    public int attemptsInCurrentCycle() {
        return Math.max(1, attemptNumber - attemptOffset);
    }
}
