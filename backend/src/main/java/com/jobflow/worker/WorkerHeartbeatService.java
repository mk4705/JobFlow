package com.jobflow.worker;

import com.jobflow.service.WorkerService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registers this worker in PostgreSQL, emits periodic heartbeats, and marks offline workers.
 */
@Service
@ConditionalOnProperty(name = "jobflow.worker.enabled", havingValue = "true")
public class WorkerHeartbeatService {

    private static final Logger log = LoggerFactory.getLogger(WorkerHeartbeatService.class);

    private final WorkerIdentity identity;
    private final JdbcTemplate jdbcTemplate;
    private final WorkerService workerService;

    public WorkerHeartbeatService(
            WorkerIdentity identity,
            JdbcTemplate jdbcTemplate,
            WorkerService workerService) {
        this.identity = identity;
        this.jdbcTemplate = jdbcTemplate;
        this.workerService = workerService;
    }

    @PostConstruct
    @Transactional
    public void registerWorker() {
        upsertHeartbeat();
        log.info("Registered worker '{}' on host '{}' (PID {})",
                identity.getWorkerId(), identity.getHostName(), identity.getPid());
    }

    @Scheduled(fixedDelayString = "${jobflow.worker.heartbeat-interval-ms:5000}")
    @Transactional
    public void sendHeartbeat() {
        upsertHeartbeat();
        workerService.refreshStaleWorkers();
    }

    @PreDestroy
    @Transactional
    public void markOfflineOnShutdown() {
        jdbcTemplate.update(
                """
                UPDATE workers
                SET status = 'OFFLINE',
                    current_execution_id = NULL,
                    updated_at = NOW()
                WHERE worker_id = ?
                """,
                identity.getWorkerId());
        log.info("Marked worker '{}' OFFLINE on graceful shutdown", identity.getWorkerId());
    }

    private void upsertHeartbeat() {
        jdbcTemplate.update(
                """
                INSERT INTO workers (
                    worker_id, host_name, process_pid, status,
                    last_heartbeat_at, started_at, updated_at
                )
                VALUES (?, ?, ?, 'ONLINE', NOW(), NOW(), NOW())
                ON CONFLICT (worker_id) DO UPDATE
                SET host_name = EXCLUDED.host_name,
                    process_pid = EXCLUDED.process_pid,
                    status = 'ONLINE',
                    last_heartbeat_at = NOW(),
                    updated_at = NOW()
                """,
                identity.getWorkerId(),
                identity.getHostName(),
                identity.getPid());
    }
}
