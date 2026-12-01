package com.jobflow.service;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.dto.CreateJobRequest;
import com.jobflow.dto.JobDto;
import com.jobflow.dto.PagedResponse;
import com.jobflow.dto.UpdateJobScheduleRequest;
import com.jobflow.exception.BadRequestException;
import com.jobflow.exception.ResourceNotFoundException;
import com.jobflow.model.DemoFailureMode;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.Job;
import com.jobflow.model.JobExecution;
import com.jobflow.model.JobType;
import com.jobflow.model.ScheduleType;
import com.jobflow.model.TriggerType;
import com.jobflow.repository.JobExecutionRepository;
import com.jobflow.repository.JobRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages job definitions, schedule updates, pause/resume, and immediate manual triggers.
 */
@Service
public class JobService {

    private final JobRepository jobRepository;
    private final JobExecutionRepository executionRepository;
    private final JobPayloadValidator payloadValidator;
    private final JobMapper jobMapper;
    private final JobFlowProperties properties;

    public JobService(
            JobRepository jobRepository,
            JobExecutionRepository executionRepository,
            JobPayloadValidator payloadValidator,
            JobMapper jobMapper,
            JobFlowProperties properties) {
        this.jobRepository = jobRepository;
        this.executionRepository = executionRepository;
        this.payloadValidator = payloadValidator;
        this.jobMapper = jobMapper;
        this.properties = properties;
    }

    @Transactional
    public JobDto createJob(CreateJobRequest request, Long userId) {
        ScheduleCalculator.validateScheduleInputs(
                request.scheduleType(), request.scheduledAt(), request.intervalSeconds(), request.dailyTime());

        DemoFailureMode demoMode = request.demoFailureMode() != null ? request.demoFailureMode() : DemoFailureMode.NONE;
        if (demoMode != DemoFailureMode.NONE && !properties.getDemoMode().isEnabled()) {
            throw new BadRequestException("Demo failure modes are disabled in this environment");
        }

        String payloadJson = payloadValidator.validateAndSerialize(request.jobType(), request.payload());
        Instant now = Instant.now();

        Job job = new Job();
        job.setName(request.name().trim());
        job.setJobType(request.jobType());
        job.setPayloadJson(payloadJson);
        job.setScheduleType(request.scheduleType());
        job.setScheduledAt(request.scheduledAt());
        job.setIntervalSeconds(request.scheduleType() == ScheduleType.INTERVAL ? request.intervalSeconds() : null);
        job.setDailyTime(request.scheduleType() == ScheduleType.DAILY ? request.dailyTime().trim() : null);
        job.setPaused(false);
        job.setMaxRetries(request.maxRetries() != null ? request.maxRetries() : 2);
        job.setRetryDelaySeconds(request.retryDelaySeconds() != null ? request.retryDelaySeconds() : 10);
        job.setDemoFailureMode(demoMode);
        job.setCreatedBy(userId);
        job.setNextRunAt(ScheduleCalculator.computeInitialNextRunAt(
                request.scheduleType(), request.scheduledAt(), request.intervalSeconds(), request.dailyTime(), now));

        job = jobRepository.save(job);

        JobExecution initialExecution = null;
        if (request.scheduleType() == ScheduleType.IMMEDIATE) {
            initialExecution = createExecution(job, ExecutionStatus.PENDING, TriggerType.IMMEDIATE, now, null);
        } else if (request.scheduleType() == ScheduleType.ONCE) {
            String slotKey = ScheduleCalculator.slotKey(ScheduleType.ONCE, request.scheduledAt());
            initialExecution = createExecution(
                    job, ExecutionStatus.SCHEDULED, TriggerType.SCHEDULE, request.scheduledAt(), slotKey);
        }

        return jobMapper.toJobDto(job, initialExecution);
    }

    @Transactional(readOnly = true)
    public PagedResponse<JobDto> listJobs(String search, JobType jobType, Boolean paused, int page, int size) {
        String searchPattern = (search == null || search.isBlank())
                ? null
                : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        int boundedSize = Math.min(Math.max(size, 1), 100);
        Page<Job> jobPage = jobRepository.searchJobs(
                searchPattern, jobType, paused, PageRequest.of(Math.max(page, 0), boundedSize));

        List<JobDto> items = jobPage.getContent().stream()
                .map(job -> {
                    JobExecution latest = executionRepository
                            .findFirstByJobIdOrderByCreatedAtDescIdDesc(job.getId())
                            .orElse(null);
                    return jobMapper.toJobDto(job, latest);
                })
                .toList();

        return new PagedResponse<>(
                items, jobPage.getNumber(), jobPage.getSize(), jobPage.getTotalElements(), jobPage.getTotalPages());
    }

    @Transactional(readOnly = true)
    public JobDto getJob(Long jobId) {
        Job job = findJobOrThrow(jobId);
        JobExecution latest = executionRepository.findFirstByJobIdOrderByCreatedAtDescIdDesc(jobId).orElse(null);
        return jobMapper.toJobDto(job, latest);
    }

    @Transactional
    public JobDto updateSchedule(Long jobId, UpdateJobScheduleRequest request) {
        Job job = findJobOrThrow(jobId);
        if (request.scheduleType() == ScheduleType.IMMEDIATE) {
            throw new BadRequestException("Cannot change scheduleType to IMMEDIATE; use Run Now instead");
        }
        ScheduleCalculator.validateScheduleInputs(
                request.scheduleType(), request.scheduledAt(), request.intervalSeconds(), request.dailyTime());

        if (job.getScheduleType() == ScheduleType.ONCE) {
            List<JobExecution> activeExecutions = executionRepository.findByJobIdAndStatusIn(
                    jobId, List.of(ExecutionStatus.RUNNING, ExecutionStatus.SUCCESS));
            if (!activeExecutions.isEmpty() && request.scheduleType() == ScheduleType.ONCE) {
                throw new BadRequestException("Cannot reschedule a ONCE job that has already started or completed");
            }
        }

        Instant now = Instant.now();
        job.setScheduleType(request.scheduleType());
        job.setScheduledAt(request.scheduledAt());
        job.setIntervalSeconds(request.scheduleType() == ScheduleType.INTERVAL ? request.intervalSeconds() : null);
        job.setDailyTime(request.scheduleType() == ScheduleType.DAILY ? request.dailyTime().trim() : null);
        if (request.maxRetries() != null) {
            job.setMaxRetries(request.maxRetries());
        }
        if (request.retryDelaySeconds() != null) {
            job.setRetryDelaySeconds(request.retryDelaySeconds());
        }
        job.setNextRunAt(ScheduleCalculator.computeInitialNextRunAt(
                request.scheduleType(), request.scheduledAt(), request.intervalSeconds(), request.dailyTime(), now));
        job = jobRepository.save(job);

        if (request.scheduleType() == ScheduleType.ONCE) {
            List<JobExecution> scheduledList = executionRepository.findByJobIdAndStatusIn(
                    jobId, List.of(ExecutionStatus.SCHEDULED));
            if (!scheduledList.isEmpty()) {
                JobExecution existing = scheduledList.get(0);
                existing.setScheduledFor(request.scheduledAt());
                existing.setScheduleSlotKey(ScheduleCalculator.slotKey(ScheduleType.ONCE, request.scheduledAt()));
                existing.setMaxRetries(job.getMaxRetries());
                existing.setRetryDelaySeconds(job.getRetryDelaySeconds());
                executionRepository.save(existing);
            } else {
                createExecution(
                        job,
                        ExecutionStatus.SCHEDULED,
                        TriggerType.SCHEDULE,
                        request.scheduledAt(),
                        ScheduleCalculator.slotKey(ScheduleType.ONCE, request.scheduledAt()));
            }
        }

        JobExecution latest = executionRepository.findFirstByJobIdOrderByCreatedAtDescIdDesc(jobId).orElse(null);
        return jobMapper.toJobDto(job, latest);
    }

    @Transactional
    public JobExecution runJobNow(Long jobId) {
        Job job = findJobOrThrow(jobId);
        return createExecution(job, ExecutionStatus.PENDING, TriggerType.MANUAL_RUN, Instant.now(), null);
    }

    @Transactional
    public JobDto pauseRecurringJob(Long jobId) {
        Job job = findJobOrThrow(jobId);
        if (job.getScheduleType() != ScheduleType.INTERVAL && job.getScheduleType() != ScheduleType.DAILY) {
            throw new BadRequestException("Only INTERVAL or DAILY recurring jobs can be paused");
        }
        job.setPaused(true);
        job = jobRepository.save(job);
        JobExecution latest = executionRepository.findFirstByJobIdOrderByCreatedAtDescIdDesc(jobId).orElse(null);
        return jobMapper.toJobDto(job, latest);
    }

    @Transactional
    public JobDto resumeRecurringJob(Long jobId) {
        Job job = findJobOrThrow(jobId);
        if (job.getScheduleType() != ScheduleType.INTERVAL && job.getScheduleType() != ScheduleType.DAILY) {
            throw new BadRequestException("Only INTERVAL or DAILY recurring jobs can be resumed");
        }
        Instant now = Instant.now();
        job.setPaused(false);
        if (job.getNextRunAt() == null || !job.getNextRunAt().isAfter(now)) {
            job.setNextRunAt(ScheduleCalculator.computeInitialNextRunAt(
                    job.getScheduleType(), job.getScheduledAt(), job.getIntervalSeconds(), job.getDailyTime(), now));
        }
        job = jobRepository.save(job);
        JobExecution latest = executionRepository.findFirstByJobIdOrderByCreatedAtDescIdDesc(jobId).orElse(null);
        return jobMapper.toJobDto(job, latest);
    }

    public Job findJobOrThrow(Long jobId) {
        return jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
    }

    private JobExecution createExecution(
            Job job,
            ExecutionStatus status,
            TriggerType triggerType,
            Instant scheduledFor,
            String scheduleSlotKey) {
        JobExecution execution = new JobExecution();
        execution.setJob(job);
        execution.setStatus(status);
        execution.setTriggerType(triggerType);
        execution.setScheduledFor(scheduledFor);
        execution.setScheduleSlotKey(scheduleSlotKey);
        execution.setMaxRetries(job.getMaxRetries());
        execution.setRetryDelaySeconds(job.getRetryDelaySeconds());
        return executionRepository.save(execution);
    }
}
