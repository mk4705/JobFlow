package com.jobflow.dto;

import com.jobflow.model.DemoFailureMode;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.JobType;
import com.jobflow.model.ScheduleType;
import java.time.Instant;
import java.util.Map;

public record JobDto(
        Long id,
        String name,
        JobType jobType,
        Map<String, Object> payload,
        ScheduleType scheduleType,
        Instant scheduledAt,
        Integer intervalSeconds,
        String dailyTime,
        boolean paused,
        int maxRetries,
        int retryDelaySeconds,
        DemoFailureMode demoFailureMode,
        Instant nextRunAt,
        Instant createdAt,
        Instant updatedAt,
        Long latestExecutionId,
        ExecutionStatus latestStatus,
        Integer latestAttemptCount,
        Integer latestMaxTotalAttempts,
        String latestWorkerId,
        Instant latestExecutionAt
) {
}
