package com.jobflow.retry;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobflow.model.ExecutionStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RetryPolicyServiceTest {

    private final RetryPolicyService retryPolicyService = new RetryPolicyService();

    @Test
    void retryableFailureWithRemainingAttemptsSchedulesRetryWait() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");

        RetryPolicyService.RetryDecision decision = retryPolicyService.evaluate(
                1, 2, 15, new RetryableJobException("temporary timeout"), now);

        assertThat(decision.willRetry()).isTrue();
        assertThat(decision.nextStatus()).isEqualTo(ExecutionStatus.RETRY_WAIT);
        assertThat(decision.nextRetryAt()).isEqualTo(Instant.parse("2026-12-01T10:00:15Z"));
    }

    @Test
    void retryExhaustionMovesExecutionToDeadLetter() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");

        // maxRetries = 2 means maxTotalAttempts = 3
        RetryPolicyService.RetryDecision decision = retryPolicyService.evaluate(
                3, 2, 15, new RetryableJobException("still failing"), now);

        assertThat(decision.willRetry()).isFalse();
        assertThat(decision.nextStatus()).isEqualTo(ExecutionStatus.DEAD_LETTER);
        assertThat(decision.nextRetryAt()).isNull();
    }

    @Test
    void nonRetryableFailureMovesImmediatelyToDeadLetter() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");

        RetryPolicyService.RetryDecision decision = retryPolicyService.evaluate(
                1, 5, 10, new NonRetryableJobException("bad credentials"), now);

        assertThat(decision.willRetry()).isFalse();
        assertThat(decision.nextStatus()).isEqualTo(ExecutionStatus.DEAD_LETTER);
        assertThat(decision.nextRetryAt()).isNull();
    }
}
