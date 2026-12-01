package com.jobflow.controller;

import com.jobflow.dto.CreateJobRequest;
import com.jobflow.dto.EmailPolicyDto;
import com.jobflow.dto.ExecutionDto;
import com.jobflow.dto.JobDto;
import com.jobflow.dto.PagedResponse;
import com.jobflow.dto.UpdateJobScheduleRequest;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.JobExecution;
import com.jobflow.model.JobType;
import com.jobflow.security.JobFlowUserPrincipal;
import com.jobflow.service.EmailPolicyValidator;
import com.jobflow.service.ExecutionService;
import com.jobflow.service.JobMapper;
import com.jobflow.service.JobService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for creating, listing, inspecting, scheduling, pausing/resuming,
 * and manually triggering jobs.
 */
@RestController
@RequestMapping("/api/jobs")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class JobController {

    private final JobService jobService;
    private final ExecutionService executionService;
    private final EmailPolicyValidator emailPolicyValidator;
    private final JobMapper jobMapper;

    public JobController(
            JobService jobService,
            ExecutionService executionService,
            EmailPolicyValidator emailPolicyValidator,
            JobMapper jobMapper) {
        this.jobService = jobService;
        this.executionService = executionService;
        this.emailPolicyValidator = emailPolicyValidator;
        this.jobMapper = jobMapper;
    }

    @GetMapping("/email-policy")
    public EmailPolicyDto getEmailPolicy() {
        return emailPolicyValidator.getEmailPolicy();
    }

    @PostMapping
    public ResponseEntity<JobDto> createJob(
            @Valid @RequestBody CreateJobRequest request,
            @AuthenticationPrincipal JobFlowUserPrincipal principal) {
        Long userId = principal != null ? principal.getId() : null;
        JobDto created = jobService.createJob(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public PagedResponse<JobDto> listJobs(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) JobType jobType,
            @RequestParam(required = false) Boolean paused,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return jobService.listJobs(search, jobType, paused, page, size);
    }

    @GetMapping("/{id}")
    public JobDto getJob(@PathVariable Long id) {
        return jobService.getJob(id);
    }

    @PutMapping("/{id}/schedule")
    public JobDto updateSchedule(
            @PathVariable Long id,
            @Valid @RequestBody UpdateJobScheduleRequest request) {
        return jobService.updateSchedule(id, request);
    }

    @PostMapping("/{id}/run-now")
    public ResponseEntity<ExecutionDto> runJobNow(@PathVariable Long id) {
        JobExecution execution = jobService.runJobNow(id);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(jobMapper.toExecutionDto(execution, List.of()));
    }

    @PostMapping("/{id}/pause")
    public JobDto pauseRecurringJob(@PathVariable Long id) {
        return jobService.pauseRecurringJob(id);
    }

    @PostMapping("/{id}/resume")
    public JobDto resumeRecurringJob(@PathVariable Long id) {
        return jobService.resumeRecurringJob(id);
    }

    @GetMapping("/{id}/executions")
    public PagedResponse<ExecutionDto> listJobExecutions(
            @PathVariable Long id,
            @RequestParam(required = false) ExecutionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        jobService.findJobOrThrow(id);
        return executionService.listExecutions(status, id, page, size);
    }
}
