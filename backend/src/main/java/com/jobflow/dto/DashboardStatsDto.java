package com.jobflow.dto;

import java.util.List;

public record DashboardStatsDto(
        long totalJobs,
        long activeRecurringJobs,
        long totalExecutions,
        long scheduledExecutions,
        long pendingExecutions,
        long runningExecutions,
        long retryWaitExecutions,
        long successExecutions,
        long failedExecutions,
        long cancelledExecutions,
        long activeWorkers,
        long totalWorkers,
        double successRatePercent,
        List<StatusCountPoint> executionChart,
        List<ExecutionDto> recentExecutions
) {
    public record StatusCountPoint(String status, long count) {
    }
}
