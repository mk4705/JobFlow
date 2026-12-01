package com.jobflow.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed configuration properties bound from {@code jobflow.*} in application.yml
 * and environment variables.
 */
@ConfigurationProperties(prefix = "jobflow")
public class JobFlowProperties {

    private final Admin admin = new Admin();
    private final Cors cors = new Cors();
    private final Scheduler scheduler = new Scheduler();
    private final Worker worker = new Worker();
    private final Email email = new Email();
    private final HealthCheck healthCheck = new HealthCheck();
    private final DemoMode demoMode = new DemoMode();

    public Admin getAdmin() {
        return admin;
    }

    public Cors getCors() {
        return cors;
    }

    public Scheduler getScheduler() {
        return scheduler;
    }

    public Worker getWorker() {
        return worker;
    }

    public Email getEmail() {
        return email;
    }

    public HealthCheck getHealthCheck() {
        return healthCheck;
    }

    public DemoMode getDemoMode() {
        return demoMode;
    }

    public static List<String> splitCommaList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public static class Admin {
        private String email = "admin@jobflow.local";
        private String fullName = "JobFlow Admin";
        private String password = "";

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getFullName() {
            return fullName;
        }

        public void setFullName(String fullName) {
            this.fullName = fullName;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class Cors {
        private String allowedOrigins = "http://localhost:5173";

        public String getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(String allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        public List<String> getAllowedOriginList() {
            return splitCommaList(allowedOrigins);
        }
    }

    public static class Scheduler {
        private boolean enabled = false;
        private long pollIntervalMs = 3000;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getPollIntervalMs() {
            return pollIntervalMs;
        }

        public void setPollIntervalMs(long pollIntervalMs) {
            this.pollIntervalMs = pollIntervalMs;
        }
    }

    public static class Worker {
        private boolean enabled = false;
        private String workerId = "";
        private long pollIntervalMs = 2000;
        private long heartbeatIntervalMs = 5000;
        private int claimLeaseSeconds = 60;
        private int offlineThresholdSeconds = 20;
        private int taskTimeoutSeconds = 45;
        private long recoveryPollIntervalMs = 10000;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getWorkerId() {
            return workerId;
        }

        public void setWorkerId(String workerId) {
            this.workerId = workerId;
        }

        public long getPollIntervalMs() {
            return pollIntervalMs;
        }

        public void setPollIntervalMs(long pollIntervalMs) {
            this.pollIntervalMs = pollIntervalMs;
        }

        public long getHeartbeatIntervalMs() {
            return heartbeatIntervalMs;
        }

        public void setHeartbeatIntervalMs(long heartbeatIntervalMs) {
            this.heartbeatIntervalMs = heartbeatIntervalMs;
        }

        public int getClaimLeaseSeconds() {
            return claimLeaseSeconds;
        }

        public void setClaimLeaseSeconds(int claimLeaseSeconds) {
            this.claimLeaseSeconds = claimLeaseSeconds;
        }

        public int getOfflineThresholdSeconds() {
            return offlineThresholdSeconds;
        }

        public void setOfflineThresholdSeconds(int offlineThresholdSeconds) {
            this.offlineThresholdSeconds = offlineThresholdSeconds;
        }

        public int getTaskTimeoutSeconds() {
            return taskTimeoutSeconds;
        }

        public void setTaskTimeoutSeconds(int taskTimeoutSeconds) {
            this.taskTimeoutSeconds = taskTimeoutSeconds;
        }

        public long getRecoveryPollIntervalMs() {
            return recoveryPollIntervalMs;
        }

        public void setRecoveryPollIntervalMs(long recoveryPollIntervalMs) {
            this.recoveryPollIntervalMs = recoveryPollIntervalMs;
        }
    }

    public static class Email {
        private String from = "no-reply@jobflow.local";
        private String allowlist = "@jobflow.local,@example.com";
        private int maxPerHour = 30;

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from;
        }

        public String getAllowlist() {
            return allowlist;
        }

        public void setAllowlist(String allowlist) {
            this.allowlist = allowlist;
        }

        public List<String> getAllowlistEntries() {
            return splitCommaList(allowlist);
        }

        public int getMaxPerHour() {
            return maxPerHour;
        }

        public void setMaxPerHour(int maxPerHour) {
            this.maxPerHour = maxPerHour;
        }
    }

    public static class HealthCheck {
        private String allowedHosts = "example.com,httpbin.org,api.github.com";
        private int connectTimeoutMs = 5000;
        private int readTimeoutMs = 8000;

        public String getAllowedHosts() {
            return allowedHosts;
        }

        public void setAllowedHosts(String allowedHosts) {
            this.allowedHosts = allowedHosts;
        }

        public List<String> getAllowedHostList() {
            return splitCommaList(allowedHosts);
        }

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(int readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }
    }

    public static class DemoMode {
        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
