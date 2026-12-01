package com.jobflow.dto;

import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.JobType;
import com.jobflow.model.TriggerType;
import java.time.Instant;
import java.util.List;

public record ExecutionDto(
        Long id,
        Long jobId,
        String jobName,
        JobType jobType,
        ExecutionStatus status,
        TriggerType triggerType,
        Instant scheduledFor,
        Instant nextRetryAt,
        int attemptCount,
        int maxRetries,
        int maxTotalAttempts,
        int retryDelaySeconds,
        String claimedByWorkerId,
        Instant claimedAt,
        Instant claimExpiresAt,
        Instant startedAt,
        Instant finishedAt,
        String resultSummary,
        String lastError,
        Instant createdAt,
        List<ArtifactDto> artifacts
) {
}
