package com.jobflow.handler;

import com.jobflow.model.Job;
import com.jobflow.model.JobType;
import com.jobflow.worker.ClaimedExecution;

/**
 * Contract implemented by each concrete job type handler.
 */
public interface JobHandler {

    JobType supportedType();

    JobExecutionResult execute(Job job, ClaimedExecution claimedExecution);
}
