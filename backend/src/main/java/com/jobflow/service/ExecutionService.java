package com.jobflow.service;

import com.jobflow.dto.AttemptDto;
import com.jobflow.dto.ExecutionDto;
import com.jobflow.dto.PagedResponse;
import com.jobflow.exception.ResourceNotFoundException;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.JobArtifact;
import com.jobflow.model.JobExecution;
import com.jobflow.model.TriggerType;
import com.jobflow.repository.JobArtifactRepository;
import com.jobflow.repository.JobAttemptRepository;
import com.jobflow.repository.JobExecutionRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queries and manages execution lifecycle actions (cancel, manual retry, attempt logs).
 */
@Service
public class ExecutionService {

    private final JobExecutionRepository executionRepository;
    private final JobAttemptRepository attemptRepository;
    private final JobArtifactRepository artifactRepository;
    private final ExecutionStateMachine stateMachine;
    private final JobMapper jobMapper;

    public ExecutionService(
            JobExecutionRepository executionRepository,
            JobAttemptRepository attemptRepository,
            JobArtifactRepository artifactRepository,
            ExecutionStateMachine stateMachine,
            JobMapper jobMapper) {
        this.executionRepository = executionRepository;
        this.attemptRepository = attemptRepository;
        this.artifactRepository = artifactRepository;
        this.stateMachine = stateMachine;
        this.jobMapper = jobMapper;
    }

    @Transactional(readOnly = true)
    public PagedResponse<ExecutionDto> listExecutions(ExecutionStatus status, Long jobId, int page, int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        Page<JobExecution> resultPage = executionRepository.searchExecutions(
                status, jobId, PageRequest.of(Math.max(page, 0), boundedSize));
        List<ExecutionDto> items = resultPage.getContent().stream()
                .map(exec -> {
                    List<JobArtifact> artifacts = artifactRepository.findByExecutionIdOrderByCreatedAtDesc(exec.getId());
                    return jobMapper.toExecutionDto(exec, artifacts);
                })
                .toList();
        return new PagedResponse<>(
                items, resultPage.getNumber(), resultPage.getSize(), resultPage.getTotalElements(), resultPage.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ExecutionDto getExecution(Long executionId) {
        JobExecution execution = executionRepository.findWithJobById(executionId)
                .orElseThrow(() -> new ResourceNotFoundException("Execution not found: " + executionId));
        List<JobArtifact> artifacts = artifactRepository.findByExecutionIdOrderByCreatedAtDesc(executionId);
        return jobMapper.toExecutionDto(execution, artifacts);
    }

    @Transactional(readOnly = true)
    public List<AttemptDto> getAttempts(Long executionId) {
        if (!executionRepository.existsById(executionId)) {
            throw new ResourceNotFoundException("Execution not found: " + executionId);
        }
        return attemptRepository.findByExecutionIdOrderByAttemptNumberAsc(executionId)
                .stream()
                .map(jobMapper::toAttemptDto)
                .toList();
    }

    @Transactional
    public ExecutionDto cancelExecution(Long executionId) {
        JobExecution execution = executionRepository.findWithJobById(executionId)
                .orElseThrow(() -> new ResourceNotFoundException("Execution not found: " + executionId));

        stateMachine.validateTransition(execution.getStatus(), ExecutionStatus.CANCELLED);

        execution.setStatus(ExecutionStatus.CANCELLED);
        execution.setNextRetryAt(null);
        execution.setClaimedByWorkerId(null);
        execution.setClaimedAt(null);
        execution.setClaimExpiresAt(null);
        execution.setFinishedAt(Instant.now());
        execution.setResultSummary("Execution cancelled by administrator");
        execution = executionRepository.save(execution);

        List<JobArtifact> artifacts = artifactRepository.findByExecutionIdOrderByCreatedAtDesc(executionId);
        return jobMapper.toExecutionDto(execution, artifacts);
    }

    /**
     * Re-queues a DEAD_LETTER execution for a fresh retry cycle while preserving all
     * prior {@code job_attempts} rows.
     */
    @Transactional
    public ExecutionDto manualRetry(Long executionId) {
        JobExecution execution = executionRepository.findWithJobById(executionId)
                .orElseThrow(() -> new ResourceNotFoundException("Execution not found: " + executionId));

        stateMachine.validateTransition(execution.getStatus(), ExecutionStatus.PENDING);

        execution.setStatus(ExecutionStatus.PENDING);
        execution.setTriggerType(TriggerType.MANUAL_RETRY);
        execution.setAttemptOffset(execution.getAttemptCount());
        execution.setScheduledFor(Instant.now());
        execution.setNextRetryAt(null);
        execution.setClaimedByWorkerId(null);
        execution.setClaimedAt(null);
        execution.setClaimExpiresAt(null);
        execution.setStartedAt(null);
        execution.setFinishedAt(null);
        execution.setLastError(null);
        execution.setResultSummary("Manually queued for retry by administrator");
        execution = executionRepository.save(execution);

        List<JobArtifact> artifacts = artifactRepository.findByExecutionIdOrderByCreatedAtDesc(executionId);
        return jobMapper.toExecutionDto(execution, artifacts);
    }
}
