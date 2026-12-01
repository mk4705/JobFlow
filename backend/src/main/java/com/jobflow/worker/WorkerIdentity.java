package com.jobflow.worker;

import com.jobflow.config.JobFlowProperties;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.springframework.stereotype.Component;

/**
 * Resolves the unique identity of this worker JVM process.
 */
@Component
public class WorkerIdentity {

    private final String workerId;
    private final String hostName;
    private final long pid;

    public WorkerIdentity(JobFlowProperties properties) {
        this.hostName = resolveHostName();
        this.pid = ProcessHandle.current().pid();
        String configured = properties.getWorker().getWorkerId();
        if (configured != null && !configured.isBlank()) {
            this.workerId = configured.trim();
        } else {
            this.workerId = "worker-" + this.hostName + "-" + this.pid;
        }
    }

    private String resolveHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException ex) {
            return "unknown-host";
        }
    }

    public String getWorkerId() {
        return workerId;
    }

    public String getHostName() {
        return hostName;
    }

    public long getPid() {
        return pid;
    }
}
