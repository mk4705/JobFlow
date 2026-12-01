package com.jobflow.handler;

import com.jobflow.model.JobType;
import com.jobflow.retry.NonRetryableJobException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Looks up the appropriate {@link JobHandler} for a {@link JobType}.
 */
@Component
public class JobHandlerRegistry {

    private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class);

    public JobHandlerRegistry(List<JobHandler> handlerList) {
        for (JobHandler handler : handlerList) {
            handlers.put(handler.supportedType(), handler);
        }
    }

    public JobHandler getHandler(JobType jobType) {
        JobHandler handler = handlers.get(jobType);
        if (handler == null) {
            throw new NonRetryableJobException("No handler registered for jobType: " + jobType);
        }
        return handler;
    }
}
