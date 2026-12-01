package com.jobflow.model;

/**
 * How an execution record was triggered.
 */
public enum TriggerType {
    IMMEDIATE,
    SCHEDULE,
    MANUAL_RUN,
    MANUAL_RETRY
}
