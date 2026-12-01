package com.jobflow.worker;

import com.jobflow.model.ExecutionStatus;
import com.jobflow.retry.RetryPolicyService;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Performs atomic PostgreSQL job claiming ({@code SELECT ... FOR UPDATE SKIP LOCKED}),
 * ownership-verified completion updates, and abandoned-lease recovery.
 *
 * <p><b>Important distributed systems note:</b> Claim expiration + recovery provides
 * <b>at-least-once</b> execution semantics. If a worker crashes or loses its lease after
 * performing an external side effect, another worker may re-execute the job.
 */
@Repository
public class JobClaimRepository {

    private static final Logger log = LoggerFactory.getLogger(JobClaimRepository.class);

    private final JdbcTemplate jdbcTemplate;
    private final RetryPolicyService retryPolicyService;

    public JobClaimRepository(JdbcTemplate jdbcTemplate, RetryPolicyService retryPolicyService) {
        this.jdbcTemplate = jdbcTemplate;
        this.retryPolicyService = retryPolicyService;
    }

    /**
     * Atomically claims the oldest eligible execution using PostgreSQL
     * {@code FOR UPDATE SKIP LOCKED}. The database transaction commits immediately after
     * claiming so no DB lock or connection is held during external HTTP/SMTP work.
     */
    @Transactional
    public Optional<ClaimedExecution> claimNextEligibleExecution(String workerId, int leaseSeconds) {
        List<Map<String, Object>> claimedRows = jdbcTemplate.queryForList(
                """
                WITH next_job AS (
                    SELECT id
                    FROM job_executions
                    WHERE status = 'PENDING'
                       OR (status = 'RETRY_WAIT' AND next_retry_at IS NOT NULL AND next_retry_at <= NOW())
                       OR (status = 'SCHEDULED' AND scheduled_for <= NOW())
                    ORDER BY COALESCE(next_retry_at, scheduled_for, created_at) ASC, id ASC
                    FOR UPDATE SKIP LOCKED
                    LIMIT 1
                )
                UPDATE job_executions je
                SET status = 'RUNNING',
                    claimed_by_worker_id = ?,
                    claimed_at = NOW(),
                    claim_expires_at = NOW() + (? * INTERVAL '1 second'),
                    started_at = COALESCE(je.started_at, NOW()),
                    attempt_count = je.attempt_count + 1,
                    updated_at = NOW()
                FROM next_job
                WHERE je.id = next_job.id
                RETURNING je.id, je.job_id, je.attempt_count, je.attempt_offset,
                          je.max_retries, je.retry_delay_seconds
                """,
                workerId,
                leaseSeconds);

        if (claimedRows.isEmpty()) {
            return Optional.empty();
        }

        Map<String, Object> row = claimedRows.get(0);
        Long executionId = ((Number) row.get("id")).longValue();
        Long jobId = ((Number) row.get("job_id")).longValue();
        int attemptNumber = ((Number) row.get("attempt_count")).intValue();
        int attemptOffset = ((Number) row.get("attempt_offset")).intValue();
        int maxRetries = ((Number) row.get("max_retries")).intValue();
        int retryDelaySeconds = ((Number) row.get("retry_delay_seconds")).intValue();

        Instant startedAt = Instant.now();
        Long attemptId = jdbcTemplate.queryForObject(
                """
                INSERT INTO job_attempts (execution_id, attempt_number, worker_id, started_at, created_at)
                VALUES (?, ?, ?, ?, NOW())
                RETURNING id
                """,
                Long.class,
                executionId,
                attemptNumber,
                workerId,
                Timestamp.from(startedAt));

        jdbcTemplate.update(
                """
                UPDATE workers
                SET current_execution_id = ?,
                    last_heartbeat_at = NOW(),
                    status = 'ONLINE',
                    updated_at = NOW()
                WHERE worker_id = ?
                """,
                executionId,
                workerId);

        return Optional.of(new ClaimedExecution(
                executionId,
                jobId,
                attemptId,
                attemptNumber,
                attemptOffset,
                maxRetries,
                retryDelaySeconds,
                startedAt));
    }

    /**
     * Marks a claimed execution as {@code SUCCESS}, verifying that this worker still owns
     * the running lease.
     */
    @Transactional
    public boolean markAttemptSuccess(ClaimedExecution claimed, String workerId, String outputSummary) {
        Instant finishedAt = Instant.now();
        long durationMs = Math.max(0L, Duration.between(claimed.attemptStartedAt(), finishedAt).toMillis());

        int updated = jdbcTemplate.update(
                """
                UPDATE job_executions
                SET status = 'SUCCESS',
                    finished_at = ?,
                    claim_expires_at = NULL,
                    next_retry_at = NULL,
                    result_summary = ?,
                    last_error = NULL,
                    updated_at = NOW()
                WHERE id = ?
                  AND status = 'RUNNING'
                  AND claimed_by_worker_id = ?
                """,
                Timestamp.from(finishedAt),
                outputSummary,
                claimed.executionId(),
                workerId);

        if (updated == 0) {
            log.warn("Worker {} lost ownership of execution {} before recording SUCCESS",
                    workerId, claimed.executionId());
            clearWorkerCurrentExecution(workerId, claimed.executionId());
            return false;
        }

        jdbcTemplate.update(
                """
                UPDATE job_attempts
                SET finished_at = ?,
                    duration_ms = ?,
                    success = TRUE,
                    output_summary = ?
                WHERE id = ?
                """,
                Timestamp.from(finishedAt),
                durationMs,
                outputSummary,
                claimed.attemptId());

        jdbcTemplate.update(
                """
                UPDATE workers
                SET current_execution_id = NULL,
                    completed_count = completed_count + 1,
                    last_heartbeat_at = NOW(),
                    updated_at = NOW()
                WHERE worker_id = ?
                """,
                workerId);

        return true;
    }

    /**
     * Transitions a failed execution to {@code RETRY_WAIT} or {@code DEAD_LETTER},
     * verifying worker ownership first.
     */
    @Transactional
    public boolean markAttemptFailure(
            ClaimedExecution claimed,
            String workerId,
            Throwable failure) {
        Instant finishedAt = Instant.now();
        long durationMs = Math.max(0L, Duration.between(claimed.attemptStartedAt(), finishedAt).toMillis());

        RetryPolicyService.RetryDecision decision = retryPolicyService.evaluate(
                claimed.attemptsInCurrentCycle(),
                claimed.maxRetries(),
                claimed.retryDelaySeconds(),
                failure,
                finishedAt);

        String errorMessage = formatError(failure);
        Timestamp nextRetryTs = decision.nextRetryAt() != null ? Timestamp.from(decision.nextRetryAt()) : null;
        Timestamp finishedTs = decision.nextStatus() == ExecutionStatus.DEAD_LETTER
                ? Timestamp.from(finishedAt)
                : null;

        int updated = jdbcTemplate.update(
                """
                UPDATE job_executions
                SET status = ?,
                    next_retry_at = ?,
                    finished_at = ?,
                    claimed_by_worker_id = NULL,
                    claimed_at = NULL,
                    claim_expires_at = NULL,
                    last_error = ?,
                    result_summary = ?,
                    updated_at = NOW()
                WHERE id = ?
                  AND status = 'RUNNING'
                  AND claimed_by_worker_id = ?
                """,
                decision.nextStatus().name(),
                nextRetryTs,
                finishedTs,
                errorMessage,
                decision.willRetry()
                        ? "Attempt " + claimed.attemptNumber() + " failed; scheduled retry at " + decision.nextRetryAt()
                        : "Execution moved to DEAD_LETTER after " + claimed.attemptNumber() + " attempt(s)",
                claimed.executionId(),
                workerId);

        if (updated == 0) {
            log.warn("Worker {} lost ownership of execution {} before recording failure",
                    workerId, claimed.executionId());
            clearWorkerCurrentExecution(workerId, claimed.executionId());
            return false;
        }

        jdbcTemplate.update(
                """
                UPDATE job_attempts
                SET finished_at = ?,
                    duration_ms = ?,
                    success = FALSE,
                    error_message = ?,
                    next_retry_at = ?
                WHERE id = ?
                """,
                Timestamp.from(finishedAt),
                durationMs,
                errorMessage,
                nextRetryTs,
                claimed.attemptId());

        jdbcTemplate.update(
                """
                UPDATE workers
                SET current_execution_id = NULL,
                    failed_count = failed_count + 1,
                    last_heartbeat_at = NOW(),
                    updated_at = NOW()
                WHERE worker_id = ?
                """,
                workerId);

        return true;
    }

    /**
     * Recovers executions whose worker lease expired (e.g., process crash or unhandled hang).
     */
    @Transactional
    public int recoverAbandonedExecutions() {
        List<Map<String, Object>> expired = jdbcTemplate.queryForList(
                """
                SELECT id, attempt_count, attempt_offset, max_retries, retry_delay_seconds, claimed_by_worker_id
                FROM job_executions
                WHERE status = 'RUNNING'
                  AND claim_expires_at IS NOT NULL
                  AND claim_expires_at < NOW()
                FOR UPDATE SKIP LOCKED
                """);

        int recovered = 0;
        Instant now = Instant.now();

        for (Map<String, Object> row : expired) {
            Long executionId = ((Number) row.get("id")).longValue();
            int attemptCount = ((Number) row.get("attempt_count")).intValue();
            int attemptOffset = ((Number) row.get("attempt_offset")).intValue();
            int maxRetries = ((Number) row.get("max_retries")).intValue();
            int retryDelaySeconds = ((Number) row.get("retry_delay_seconds")).intValue();
            String previousWorker = (String) row.get("claimed_by_worker_id");

            int cycleAttempts = Math.max(1, attemptCount - attemptOffset);
            RetryPolicyService.RetryDecision decision = retryPolicyService.evaluate(
                    cycleAttempts,
                    maxRetries,
                    retryDelaySeconds,
                    new RuntimeException("Abandoned lease expired"),
                    now);

            String reason = "Claim lease expired on worker '" + previousWorker
                    + "'; recovered under at-least-once policy";
            Timestamp nextRetryTs = decision.nextRetryAt() != null ? Timestamp.from(decision.nextRetryAt()) : null;
            Timestamp finishedTs = decision.nextStatus() == ExecutionStatus.DEAD_LETTER
                    ? Timestamp.from(now)
                    : null;

            jdbcTemplate.update(
                    """
                    UPDATE job_executions
                    SET status = ?,
                        next_retry_at = ?,
                        finished_at = ?,
                        claimed_by_worker_id = NULL,
                        claimed_at = NULL,
                        claim_expires_at = NULL,
                        last_error = ?,
                        result_summary = ?,
                        updated_at = NOW()
                    WHERE id = ?
                    """,
                    decision.nextStatus().name(),
                    nextRetryTs,
                    finishedTs,
                    reason,
                    decision.willRetry()
                            ? "Recovered abandoned execution; retry scheduled at " + decision.nextRetryAt()
                            : "Recovered abandoned execution moved to DEAD_LETTER",
                    executionId);

            jdbcTemplate.update(
                    """
                    UPDATE job_attempts
                    SET finished_at = ?,
                        duration_ms = EXTRACT(EPOCH FROM (? - started_at))::BIGINT * 1000,
                        success = FALSE,
                        error_message = ?,
                        next_retry_at = ?
                    WHERE execution_id = ?
                      AND attempt_number = ?
                      AND finished_at IS NULL
                    """,
                    Timestamp.from(now),
                    Timestamp.from(now),
                    reason,
                    nextRetryTs,
                    executionId,
                    attemptCount);

            if (previousWorker != null) {
                jdbcTemplate.update(
                        """
                        UPDATE workers
                        SET current_execution_id = NULL,
                            failed_count = failed_count + 1,
                            updated_at = NOW()
                        WHERE worker_id = ?
                          AND current_execution_id = ?
                        """,
                        previousWorker,
                        executionId);
            }

            recovered++;
            log.warn("Recovered abandoned execution {} (previousWorker={}, nextStatus={})",
                    executionId, previousWorker, decision.nextStatus());
        }
        return recovered;
    }

    private void clearWorkerCurrentExecution(String workerId, Long executionId) {
        jdbcTemplate.update(
                """
                UPDATE workers
                SET current_execution_id = NULL,
                    updated_at = NOW()
                WHERE worker_id = ?
                  AND current_execution_id = ?
                """,
                workerId,
                executionId);
    }

    private String formatError(Throwable failure) {
        String message = failure.getMessage();
        if (message == null || message.isBlank()) {
            message = failure.getClass().getSimpleName();
        }
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }
}
