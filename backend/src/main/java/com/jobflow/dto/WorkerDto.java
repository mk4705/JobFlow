package com.jobflow.dto;

import com.jobflow.model.WorkerStatus;
import java.time.Instant;

public record WorkerDto(
        String workerId,
        String hostName,
        Long processPid,
        WorkerStatus status,
        Instant lastHeartbeatAt,
        Long currentExecutionId,
        long completedCount,
        long failedCount,
        Instant startedAt
) {
}
