package com.jobflow.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobflow.dto.ArtifactDto;
import com.jobflow.dto.AttemptDto;
import com.jobflow.dto.ExecutionDto;
import com.jobflow.dto.JobDto;
import com.jobflow.dto.WorkerDto;
import com.jobflow.model.Job;
import com.jobflow.model.JobArtifact;
import com.jobflow.model.JobAttempt;
import com.jobflow.model.JobExecution;
import com.jobflow.model.WorkerNode;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Maps JPA entities to clean REST API DTOs.
 */
@Component
public class JobMapper {

    private final JobPayloadValidator payloadValidator;
    private final ObjectMapper objectMapper;

    public JobMapper(JobPayloadValidator payloadValidator, ObjectMapper objectMapper) {
        this.payloadValidator = payloadValidator;
        this.objectMapper = objectMapper;
    }

    public JobDto toJobDto(Job job, JobExecution latestExecution) {
        return new JobDto(
                job.getId(),
                job.getName(),
                job.getJobType(),
                payloadValidator.parsePayload(job.getPayloadJson()),
                job.getScheduleType(),
                job.getScheduledAt(),
                job.getIntervalSeconds(),
                job.getDailyTime(),
                job.isPaused(),
                job.getMaxRetries(),
                job.getRetryDelaySeconds(),
                job.getDemoFailureMode(),
                job.getNextRunAt(),
                job.getCreatedAt(),
                job.getUpdatedAt(),
                latestExecution != null ? latestExecution.getId() : null,
                latestExecution != null ? latestExecution.getStatus() : null,
                latestExecution != null ? latestExecution.getAttemptCount() : null,
                latestExecution != null ? latestExecution.getMaxTotalAttempts() : null,
                latestExecution != null ? latestExecution.getClaimedByWorkerId() : null,
                latestExecution != null ? latestExecution.getCreatedAt() : null);
    }

    public ExecutionDto toExecutionDto(JobExecution execution, List<JobArtifact> artifacts) {
        List<ArtifactDto> artifactDtos = artifacts == null
                ? List.of()
                : artifacts.stream().map(this::toArtifactDto).toList();
        return new ExecutionDto(
                execution.getId(),
                execution.getJob().getId(),
                execution.getJob().getName(),
                execution.getJob().getJobType(),
                execution.getStatus(),
                execution.getTriggerType(),
                execution.getScheduledFor(),
                execution.getNextRetryAt(),
                execution.getAttemptCount(),
                execution.getMaxRetries(),
                execution.getMaxTotalAttempts(),
                execution.getRetryDelaySeconds(),
                execution.getClaimedByWorkerId(),
                execution.getClaimedAt(),
                execution.getClaimExpiresAt(),
                execution.getStartedAt(),
                execution.getFinishedAt(),
                execution.getResultSummary(),
                execution.getLastError(),
                execution.getCreatedAt(),
                artifactDtos);
    }

    public AttemptDto toAttemptDto(JobAttempt attempt) {
        return new AttemptDto(
                attempt.getId(),
                attempt.getExecutionId(),
                attempt.getAttemptNumber(),
                attempt.getWorkerId(),
                attempt.getStartedAt(),
                attempt.getFinishedAt(),
                attempt.getDurationMs(),
                attempt.getSuccess(),
                attempt.getErrorMessage(),
                attempt.getNextRetryAt(),
                attempt.getOutputSummary());
    }

    public ArtifactDto toArtifactDto(JobArtifact artifact) {
        Map<String, Object> summary;
        try {
            summary = objectMapper.readValue(artifact.getSummaryJson(), new TypeReference<>() {});
        } catch (Exception ex) {
            summary = Map.of();
        }
        return new ArtifactDto(
                artifact.getId(),
                artifact.getExecutionId(),
                artifact.getJobId(),
                artifact.getFileName(),
                artifact.getContentType(),
                artifact.getFileSizeBytes(),
                summary,
                artifact.getCreatedAt());
    }

    public WorkerDto toWorkerDto(WorkerNode worker) {
        return new WorkerDto(
                worker.getWorkerId(),
                worker.getHostName(),
                worker.getProcessPid(),
                worker.getStatus(),
                worker.getLastHeartbeatAt(),
                worker.getCurrentExecutionId(),
                worker.getCompletedCount(),
                worker.getFailedCount(),
                worker.getStartedAt());
    }
}
