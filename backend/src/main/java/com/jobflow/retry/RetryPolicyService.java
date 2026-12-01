package com.jobflow.retry;

import com.jobflow.model.ExecutionStatus;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Decides whether a failed job attempt should transition to {@code RETRY_WAIT} or
 * {@code DEAD_LETTER}.
 *
 * <p>Maximum total attempts = {@code 1 initial attempt + maxRetries}.
 */
@Service
public class RetryPolicyService {

    public RetryDecision evaluate(
            int attemptsInCurrentCycle,
            int maxRetries,
            int retryDelaySeconds,
            Throwable failure,
            Instant now) {
        int maxTotalAttempts = 1 + Math.max(0, maxRetries);
        boolean isRetryableError = !(failure instanceof NonRetryableJobException);
        boolean hasAttemptsRemaining = attemptsInCurrentCycle < maxTotalAttempts;

        if (isRetryableError && hasAttemptsRemaining) {
            Instant nextRetryAt = now.plusSeconds(Math.max(1, retryDelaySeconds));
            return new RetryDecision(ExecutionStatus.RETRY_WAIT, nextRetryAt, true);
        }
        return new RetryDecision(ExecutionStatus.DEAD_LETTER, null, false);
    }

    public record RetryDecision(ExecutionStatus nextStatus, Instant nextRetryAt, boolean willRetry) {
    }
}
