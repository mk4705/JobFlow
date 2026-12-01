package com.jobflow.retry;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.model.DemoFailureMode;
import com.jobflow.model.Job;
import org.springframework.stereotype.Component;

/**
 * Injects deterministic failures before any real external side effect when
 * {@code jobflow.demo-mode.enabled=true}. Disabled by default outside demo environments.
 */
@Component
public class DemoFailureInjector {

    private final JobFlowProperties properties;

    public DemoFailureInjector(JobFlowProperties properties) {
        this.properties = properties;
    }

    public void maybeFailBeforeExecution(Job job, int attemptInCurrentCycle) {
        if (!properties.getDemoMode().isEnabled()) {
            return;
        }
        DemoFailureMode mode = job.getDemoFailureMode();
        if (mode == null || mode == DemoFailureMode.NONE) {
            return;
        }
        switch (mode) {
            case FAIL_FIRST_1 -> {
                if (attemptInCurrentCycle == 1) {
                    throw new RetryableJobException(
                            "Demo failure injected on attempt 1 of cycle (FAIL_FIRST_1)");
                }
            }
            case FAIL_FIRST_2 -> {
                if (attemptInCurrentCycle <= 2) {
                    throw new RetryableJobException(
                            "Demo failure injected on attempt " + attemptInCurrentCycle + " of cycle (FAIL_FIRST_2)");
                }
            }
            case ALWAYS_FAIL -> throw new RetryableJobException(
                    "Demo failure injected on attempt " + attemptInCurrentCycle + " (ALWAYS_FAIL)");
            case NONE -> {
            }
        }
    }
}
