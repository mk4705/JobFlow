package com.jobflow.dto;

import com.jobflow.model.ScheduleType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record UpdateJobScheduleRequest(
        @NotNull(message = "Schedule type is required")
        ScheduleType scheduleType,

        Instant scheduledAt,

        @Min(value = 5, message = "Interval must be at least 5 seconds")
        @Max(value = 86400, message = "Interval must be at most 86400 seconds")
        Integer intervalSeconds,

        String dailyTime,

        @Min(value = 0, message = "Max retries cannot be negative")
        @Max(value = 20, message = "Max retries cannot exceed 20")
        Integer maxRetries,

        @Min(value = 1, message = "Retry delay must be at least 1 second")
        @Max(value = 86400, message = "Retry delay cannot exceed 86400 seconds")
        Integer retryDelaySeconds
) {
}
