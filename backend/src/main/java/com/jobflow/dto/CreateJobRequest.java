package com.jobflow.dto;

import com.jobflow.model.DemoFailureMode;
import com.jobflow.model.JobType;
import com.jobflow.model.ScheduleType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;

public record CreateJobRequest(
        @NotBlank(message = "Job name is required")
        @Size(max = 200, message = "Job name must be 200 characters or less")
        String name,

        @NotNull(message = "Job type is required")
        JobType jobType,

        @NotNull(message = "Job payload is required")
        Map<String, Object> payload,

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
        Integer retryDelaySeconds,

        DemoFailureMode demoFailureMode
) {
}
