package com.jobflow.controller;

import com.jobflow.dto.ArtifactDto;
import com.jobflow.dto.AttemptDto;
import com.jobflow.dto.ExecutionDto;
import com.jobflow.dto.PagedResponse;
import com.jobflow.exception.ResourceNotFoundException;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.repository.JobExecutionRepository;
import com.jobflow.service.ArtifactService;
import com.jobflow.service.ExecutionService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for inspecting job executions, attempt logs, dead-letter failures,
 * cancellation, manual retries, and execution artifacts.
 */
@RestController
@RequestMapping("/api/executions")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ExecutionController {

    private final ExecutionService executionService;
    private final ArtifactService artifactService;
    private final JobExecutionRepository executionRepository;

    public ExecutionController(
            ExecutionService executionService,
            ArtifactService artifactService,
            JobExecutionRepository executionRepository) {
        this.executionService = executionService;
        this.artifactService = artifactService;
        this.executionRepository = executionRepository;
    }

    @GetMapping
    public PagedResponse<ExecutionDto> listExecutions(
            @RequestParam(required = false) ExecutionStatus status,
            @RequestParam(required = false) Long jobId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return executionService.listExecutions(status, jobId, page, size);
    }

    @GetMapping("/dead-letter")
    public PagedResponse<ExecutionDto> listDeadLetterExecutions(
            @RequestParam(required = false) Long jobId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return executionService.listExecutions(ExecutionStatus.DEAD_LETTER, jobId, page, size);
    }

    @GetMapping("/{id}")
    public ExecutionDto getExecution(@PathVariable Long id) {
        return executionService.getExecution(id);
    }

    @GetMapping("/{id}/attempts")
    public List<AttemptDto> getAttempts(@PathVariable Long id) {
        return executionService.getAttempts(id);
    }

    @PostMapping("/{id}/cancel")
    public ExecutionDto cancelExecution(@PathVariable Long id) {
        return executionService.cancelExecution(id);
    }

    @PostMapping("/{id}/retry")
    public ExecutionDto retryExecution(@PathVariable Long id) {
        return executionService.manualRetry(id);
    }

    @GetMapping("/{id}/artifacts")
    public List<ArtifactDto> listExecutionArtifacts(@PathVariable Long id) {
        if (!executionRepository.existsById(id)) {
            throw new ResourceNotFoundException("Execution not found: " + id);
        }
        return artifactService.listForExecution(id);
    }
}
