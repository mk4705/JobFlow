package com.jobflow.worker;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.handler.JobExecutionResult;
import com.jobflow.handler.JobHandler;
import com.jobflow.handler.JobHandlerRegistry;
import com.jobflow.model.Job;
import com.jobflow.repository.JobRepository;
import com.jobflow.retry.DemoFailureInjector;
import com.jobflow.retry.NonRetryableJobException;
import com.jobflow.retry.RetryableJobException;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Polls PostgreSQL for claimable executions, executes them outside any open database
 * transaction with a bounded task timeout, and persists outcomes with ownership checks.
 */
@Service
@ConditionalOnProperty(name = "jobflow.worker.enabled", havingValue = "true")
public class WorkerExecutionService {

    private static final Logger log = LoggerFactory.getLogger(WorkerExecutionService.class);

    private final WorkerIdentity identity;
    private final JobClaimRepository claimRepository;
    private final JobRepository jobRepository;
    private final JobHandlerRegistry handlerRegistry;
    private final DemoFailureInjector demoFailureInjector;
    private final JobFlowProperties properties;
    private final ExecutorService taskExecutor;

    public WorkerExecutionService(
            WorkerIdentity identity,
            JobClaimRepository claimRepository,
            JobRepository jobRepository,
            JobHandlerRegistry handlerRegistry,
            DemoFailureInjector demoFailureInjector,
            JobFlowProperties properties) {
        this.identity = identity;
        this.claimRepository = claimRepository;
        this.jobRepository = jobRepository;
        this.handlerRegistry = handlerRegistry;
        this.demoFailureInjector = demoFailureInjector;
        this.properties = properties;
        this.taskExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "jobflow-task-" + identity.getWorkerId());
            t.setDaemon(true);
            return t;
        });
    }

    @Scheduled(fixedDelayString = "${jobflow.worker.poll-interval-ms:2000}")
    public void pollAndExecuteNextJob() {
        Optional<ClaimedExecution> maybeClaimed = claimRepository.claimNextEligibleExecution(
                identity.getWorkerId(),
                properties.getWorker().getClaimLeaseSeconds());

        if (maybeClaimed.isEmpty()) {
            return;
        }

        ClaimedExecution claimed = maybeClaimed.get();
        log.info("Worker '{}' claimed execution {} (job={}, attempt={})",
                identity.getWorkerId(), claimed.executionId(), claimed.jobId(), claimed.attemptNumber());

        executeClaimed(claimed);
    }

    /**
     * Executes a claimed execution outside any open transaction, enforcing a bounded timeout.
     */
    public void executeClaimed(ClaimedExecution claimed) {
        Future<JobExecutionResult> future = null;
        try {
            Job job = jobRepository.findById(claimed.jobId())
                    .orElseThrow(() -> new NonRetryableJobException("Job definition not found: " + claimed.jobId()));

            int timeoutSeconds = Math.max(5, properties.getWorker().getTaskTimeoutSeconds());
            future = taskExecutor.submit(() -> {
                demoFailureInjector.maybeFailBeforeExecution(job, claimed.attemptsInCurrentCycle());
                JobHandler handler = handlerRegistry.getHandler(job.getJobType());
                return handler.execute(job, claimed);
            });

            JobExecutionResult result = future.get(timeoutSeconds, TimeUnit.SECONDS);
            claimRepository.markAttemptSuccess(claimed, identity.getWorkerId(), result.summary());
            log.info("Worker '{}' completed execution {} (attempt={})",
                    identity.getWorkerId(), claimed.executionId(), claimed.attemptNumber());
        } catch (TimeoutException ex) {
            if (future != null) {
                future.cancel(true);
            }
            log.warn("Worker '{}' timed out executing execution {} after {}s",
                    identity.getWorkerId(), claimed.executionId(), properties.getWorker().getTaskTimeoutSeconds());
            claimRepository.markAttemptFailure(
                    claimed,
                    identity.getWorkerId(),
                    new RetryableJobException("Task execution timed out after "
                            + properties.getWorker().getTaskTimeoutSeconds() + " seconds", ex));
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            log.warn("Worker '{}' failed execution {} (attempt={}): {}",
                    identity.getWorkerId(), claimed.executionId(), claimed.attemptNumber(), cause.getMessage());
            claimRepository.markAttemptFailure(claimed, identity.getWorkerId(), cause);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            claimRepository.markAttemptFailure(
                    claimed,
                    identity.getWorkerId(),
                    new RetryableJobException("Worker thread interrupted", ex));
        } catch (Exception ex) {
            claimRepository.markAttemptFailure(claimed, identity.getWorkerId(), ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        taskExecutor.shutdownNow();
    }
}
