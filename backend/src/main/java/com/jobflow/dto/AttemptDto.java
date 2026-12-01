package com.jobflow.dto;

import java.time.Instant;

public record AttemptDto(
        Long id,
        Long executionId,
        int attemptNumber,
        String workerId,
        Instant startedAt,
        Instant finishedAt,
        Long durationMs,
        Boolean success,
        String errorMessage,
        Instant nextRetryAt,
        String outputSummary
) {
}
