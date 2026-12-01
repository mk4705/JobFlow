package com.jobflow.service;

import com.jobflow.dto.DashboardStatsDto;
import com.jobflow.dto.ExecutionDto;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.JobArtifact;
import com.jobflow.model.JobExecution;
import com.jobflow.model.ScheduleType;
import com.jobflow.model.WorkerStatus;
import com.jobflow.repository.JobArtifactRepository;
import com.jobflow.repository.JobExecutionRepository;
import com.jobflow.repository.JobRepository;
import com.jobflow.repository.WorkerNodeRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Computes database-backed dashboard KPIs, execution status chart series, and recent executions.
 */
@Service
public class DashboardService {

    private final JobRepository jobRepository;
    private final JobExecutionRepository executionRepository;
    private final JobArtifactRepository artifactRepository;
    private final WorkerNodeRepository workerRepository;
    private final WorkerService workerService;
    private final JobMapper jobMapper;

    public DashboardService(
            JobRepository jobRepository,
            JobExecutionRepository executionRepository,
            JobArtifactRepository artifactRepository,
            WorkerNodeRepository workerRepository,
            WorkerService workerService,
            JobMapper jobMapper) {
        this.jobRepository = jobRepository;
        this.executionRepository = executionRepository;
        this.artifactRepository = artifactRepository;
        this.workerRepository = workerRepository;
        this.workerService = workerService;
        this.jobMapper = jobMapper;
    }

    @Transactional
    public DashboardStatsDto getStats() {
        workerService.refreshStaleWorkers();

        long totalJobs = jobRepository.count();
        long activeRecurringJobs = jobRepository.countByPausedFalseAndScheduleTypeIn(
                List.of(ScheduleType.INTERVAL, ScheduleType.DAILY));

        Map<ExecutionStatus, Long> counts = new EnumMap<>(ExecutionStatus.class);
        for (ExecutionStatus status : ExecutionStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : executionRepository.countGroupedByStatus()) {
            ExecutionStatus status = (ExecutionStatus) row[0];
            Long count = (Long) row[1];
            counts.put(status, count);
        }

        long scheduled = counts.get(ExecutionStatus.SCHEDULED);
        long pending = counts.get(ExecutionStatus.PENDING);
        long running = counts.get(ExecutionStatus.RUNNING);
        long retryWait = counts.get(ExecutionStatus.RETRY_WAIT);
        long success = counts.get(ExecutionStatus.SUCCESS);
        long failed = counts.get(ExecutionStatus.DEAD_LETTER);
        long cancelled = counts.get(ExecutionStatus.CANCELLED);
        long totalExecutions = scheduled + pending + running + retryWait + success + failed + cancelled;

        long completedOutcomeCount = success + failed;
        double successRate = completedOutcomeCount == 0
                ? 0.0
                : Math.round((success * 1000.0) / completedOutcomeCount) / 10.0;

        long activeWorkers = workerRepository.countByStatus(WorkerStatus.ONLINE);
        long totalWorkers = workerRepository.count();

        List<DashboardStatsDto.StatusCountPoint> chart = List.of(
                new DashboardStatsDto.StatusCountPoint("SCHEDULED", scheduled),
                new DashboardStatsDto.StatusCountPoint("PENDING", pending),
                new DashboardStatsDto.StatusCountPoint("RUNNING", running),
                new DashboardStatsDto.StatusCountPoint("RETRY_WAIT", retryWait),
                new DashboardStatsDto.StatusCountPoint("SUCCESS", success),
                new DashboardStatsDto.StatusCountPoint("DEAD_LETTER", failed),
                new DashboardStatsDto.StatusCountPoint("CANCELLED", cancelled));

        List<ExecutionDto> recent = executionRepository.findTop10ByOrderByCreatedAtDescIdDesc().stream()
                .map(exec -> {
                    List<JobArtifact> artifacts = artifactRepository.findByExecutionIdOrderByCreatedAtDesc(exec.getId());
                    return jobMapper.toExecutionDto(exec, artifacts);
                })
                .toList();

        return new DashboardStatsDto(
                totalJobs,
                activeRecurringJobs,
                totalExecutions,
                scheduled,
                pending,
                running,
                retryWait,
                success,
                failed,
                cancelled,
                activeWorkers,
                totalWorkers,
                successRate,
                chart,
                recent);
    }
}
