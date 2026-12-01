package com.jobflow.scheduler;

import com.jobflow.model.Job;
import com.jobflow.model.ScheduleType;
import com.jobflow.repository.JobRepository;
import com.jobflow.service.ScheduleCalculator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs on the {@code api} profile to:
 * <ol>
 *   <li>Promote due {@code SCHEDULED} one-time executions to {@code PENDING}.</li>
 *   <li>Materialize due recurring ({@code INTERVAL} / {@code DAILY}) job executions using
 *       a unique {@code schedule_slot_key} so duplicate executions are prevented.</li>
 * </ol>
 */
@Service
@ConditionalOnProperty(name = "jobflow.scheduler.enabled", havingValue = "true")
public class JobSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(JobSchedulerService.class);

    private final JobRepository jobRepository;
    private final JdbcTemplate jdbcTemplate;

    public JobSchedulerService(JobRepository jobRepository, JdbcTemplate jdbcTemplate) {
        this.jobRepository = jobRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(fixedDelayString = "${jobflow.scheduler.poll-interval-ms:3000}")
    @Transactional
    public void triggerDueSchedules() {
        Instant now = Instant.now();

        // 1. Promote SCHEDULED executions whose scheduled_for <= now to PENDING
        int promoted = jdbcTemplate.update(
                """
                UPDATE job_executions
                SET status = 'PENDING', updated_at = NOW()
                WHERE status = 'SCHEDULED'
                  AND scheduled_for <= ?
                """,
                Timestamp.from(now));

        if (promoted > 0) {
            log.debug("Promoted {} scheduled execution(s) to PENDING", promoted);
        }

        // 2. Materialize due recurring jobs atomically with ON CONFLICT DO NOTHING
        List<Job> dueJobs = jobRepository.findDueRecurringJobs(
                List.of(ScheduleType.INTERVAL, ScheduleType.DAILY), now);

        for (Job job : dueJobs) {
            Instant slotTime = job.getNextRunAt();
            String slotKey = ScheduleCalculator.slotKey(job.getScheduleType(), slotTime);

            int inserted = jdbcTemplate.update(
                    """
                    INSERT INTO job_executions (
                        job_id, status, trigger_type, schedule_slot_key,
                        scheduled_for, attempt_count, attempt_offset, max_retries,
                        retry_delay_seconds, created_at, updated_at
                    )
                    VALUES (?, 'PENDING', 'SCHEDULE', ?, ?, 0, 0, ?, ?, NOW(), NOW())
                    ON CONFLICT (job_id, schedule_slot_key) WHERE schedule_slot_key IS NOT NULL DO NOTHING
                    """,
                    job.getId(),
                    slotKey,
                    Timestamp.from(slotTime),
                    job.getMaxRetries(),
                    job.getRetryDelaySeconds());

            Instant nextRun = ScheduleCalculator.computeNextRecurringRun(
                    job.getScheduleType(), slotTime, job.getIntervalSeconds(), job.getDailyTime(), now);
            job.setNextRunAt(nextRun);
            jobRepository.save(job);

            if (inserted > 0) {
                log.info("Scheduled execution for recurring job {} (id={}), nextRunAt={}",
                        job.getName(), job.getId(), nextRun);
            }
        }
    }
}
