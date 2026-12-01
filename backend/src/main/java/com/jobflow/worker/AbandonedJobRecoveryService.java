package com.jobflow.worker;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Periodically scans for expired {@code RUNNING} claim leases so crashed or stalled
 * worker jobs are safely recovered.
 */
@Service
@ConditionalOnProperty(name = "jobflow.worker.enabled", havingValue = "true")
public class AbandonedJobRecoveryService {

    private final JobClaimRepository claimRepository;

    public AbandonedJobRecoveryService(JobClaimRepository claimRepository) {
        this.claimRepository = claimRepository;
    }

    @Scheduled(fixedDelayString = "${jobflow.worker.recovery-poll-interval-ms:10000}")
    public void recoverExpiredLeases() {
        claimRepository.recoverAbandonedExecutions();
    }
}
