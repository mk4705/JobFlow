package com.jobflow.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobflow.config.JobFlowProperties;
import com.jobflow.handler.JobHandlerRegistry;
import com.jobflow.model.DemoFailureMode;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.Job;
import com.jobflow.model.JobAttempt;
import com.jobflow.model.JobExecution;
import com.jobflow.model.JobType;
import com.jobflow.model.ScheduleType;
import com.jobflow.repository.JobAttemptRepository;
import com.jobflow.repository.JobExecutionRepository;
import com.jobflow.repository.JobRepository;
import com.jobflow.retry.DemoFailureInjector;
import com.jobflow.service.WorkerService;
import com.jobflow.worker.AbandonedJobRecoveryService;
import com.jobflow.worker.ClaimedExecution;
import com.jobflow.worker.JobClaimRepository;
import com.jobflow.worker.WorkerExecutionService;
import com.jobflow.worker.WorkerIdentity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * End-to-end integration tests running against the separate PostgreSQL {@code jobflow_test}
 * database with Flyway migrations and mocked {@link JavaMailSender}.
 */
@SpringBootTest(properties = {
        "jobflow.scheduler.enabled=false",
        "jobflow.worker.enabled=false",
        "jobflow.demo-mode.enabled=true",
        "jobflow.email.allowlist=@jobflow.local,@example.com,alerts@jobflow.local",
        "management.health.mail.enabled=false"
})
@ActiveProfiles("api")
@AutoConfigureMockMvc
@EnabledIf("com.jobflow.integration.TestDatabaseCondition#isConfigured")
class JobFlowPostgresIntegrationTest {

    @DynamicPropertySource
    static void configureTestDatabase(DynamicPropertyRegistry registry) {
        TestDatabaseCondition.registerProperties(registry);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobExecutionRepository executionRepository;

    @Autowired
    private JobAttemptRepository attemptRepository;

    @Autowired
    private JobClaimRepository claimRepository;

    @Autowired
    private JobHandlerRegistry handlerRegistry;

    @Autowired
    private DemoFailureInjector demoFailureInjector;

    @Autowired
    private JobFlowProperties properties;

    @Autowired
    private WorkerService workerService;

    @MockitoBean
    private JavaMailSenderImpl javaMailSender;

    @BeforeEach
    void cleanMutableTables() {
        jdbcTemplate.execute("TRUNCATE TABLE job_artifacts, job_attempts, job_executions, jobs, workers RESTART IDENTITY CASCADE");
    }

    private MockHttpSession loginAsAdmin() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@jobflow.local\",\"password\":\"TestAdminPass123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@jobflow.local"))
                .andReturn();

        return (MockHttpSession) loginResult.getRequest().getSession(false);
    }

    @Test
    void authenticationLoginMeAndLogoutFlowWorks() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        MockHttpSession session = loginAsAdmin();

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@jobflow.local"))
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(get("/api/jobs/email-policy").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedAddresses[0]").value("alerts@jobflow.local"))
                .andExpect(jsonPath("$.allowedDomains[0]").value("@jobflow.local"));

        mockMvc.perform(post("/api/auth/logout").session(session).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jobCreationSchedulePauseResumeAndCancelFlowWorksViaRestApi() throws Exception {
        MockHttpSession session = loginAsAdmin();

        String createRecurring = """
                {
                  "name": "Recurring Health Check",
                  "jobType": "HEALTH_CHECK",
                  "payload": { "targetUrl": "https://example.com" },
                  "scheduleType": "INTERVAL",
                  "intervalSeconds": 60,
                  "maxRetries": 2,
                  "retryDelaySeconds": 5
                }
                """;

        MvcResult createResult = mockMvc.perform(post("/api/jobs")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRecurring))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Recurring Health Check"))
                .andExpect(jsonPath("$.paused").value(false))
                .andReturn();

        long jobId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/jobs/" + jobId + "/pause").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paused").value(true));

        mockMvc.perform(post("/api/jobs/" + jobId + "/resume").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paused").value(false));

        mockMvc.perform(put("/api/jobs/" + jobId + "/schedule")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduleType\":\"INTERVAL\",\"intervalSeconds\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intervalSeconds").value(120));

        MvcResult runNowResult = mockMvc.perform(post("/api/jobs/" + jobId + "/run-now")
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        long execId = objectMapper.readTree(runNowResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/executions/" + execId + "/cancel").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void concurrentWorkersClaimSingleExecutionExactlyOnceUsingSkipLocked() throws Exception {
        MockHttpSession session = loginAsAdmin();

        String body = """
                {
                  "name": "Concurrent Claim Job",
                  "jobType": "GENERATE_REPORT",
                  "payload": { "reportType": "ALL_SHIPMENTS" },
                  "scheduleType": "IMMEDIATE"
                }
                """;
        mockMvc.perform(post("/api/jobs")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Optional<ClaimedExecution>>> tasks = new ArrayList<>();
            tasks.add(() -> {
                ready.countDown();
                start.await();
                return claimRepository.claimNextEligibleExecution("worker-1", 60);
            });
            tasks.add(() -> {
                ready.countDown();
                start.await();
                return claimRepository.claimNextEligibleExecution("worker-2", 60);
            });

            Future<Optional<ClaimedExecution>> f1 = pool.submit(tasks.get(0));
            Future<Optional<ClaimedExecution>> f2 = pool.submit(tasks.get(1));
            ready.await();
            start.countDown();

            Optional<ClaimedExecution> r1 = f1.get();
            Optional<ClaimedExecution> r2 = f2.get();

            long claimedCount = List.of(r1, r2).stream().filter(Optional::isPresent).count();
            assertThat(claimedCount).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void automaticRetryAndRetryExhaustionAndManualRetryWorkEndToEnd() throws Exception {
        MockHttpSession session = loginAsAdmin();

        // 1. Automatic retry: FAIL_FIRST_1 with maxRetries=2 should succeed on attempt 2 (no real email sent)
        String retryJobBody = """
                {
                  "name": "Retry Email Job",
                  "jobType": "SEND_EMAIL",
                  "payload": {
                    "recipientEmail": "student@example.com",
                    "subject": "Test Alert",
                    "message": "Hello from test"
                  },
                  "scheduleType": "IMMEDIATE",
                  "maxRetries": 2,
                  "retryDelaySeconds": 1,
                  "demoFailureMode": "FAIL_FIRST_1"
                }
                """;

        MvcResult retryJobResult = mockMvc.perform(post("/api/jobs")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(retryJobBody))
                .andExpect(status().isCreated())
                .andReturn();

        long retryExecId = objectMapper.readTree(retryJobResult.getResponse().getContentAsString())
                .get("latestExecutionId").asLong();

        WorkerExecutionService worker1 = new WorkerExecutionService(
                new WorkerIdentity(properties),
                claimRepository,
                jobRepository,
                handlerRegistry,
                demoFailureInjector,
                properties);

        try {
            worker1.pollAndExecuteNextJob();
            JobExecution afterAttempt1 = executionRepository.findById(retryExecId).orElseThrow();
            assertThat(afterAttempt1.getStatus()).isEqualTo(ExecutionStatus.RETRY_WAIT);
            assertThat(afterAttempt1.getAttemptCount()).isEqualTo(1);

            // Make next_retry_at due immediately for deterministic test execution
            jdbcTemplate.update("UPDATE job_executions SET next_retry_at = NOW() - INTERVAL '1 second' WHERE id = ?",
                    retryExecId);

            worker1.pollAndExecuteNextJob();
            JobExecution afterAttempt2 = executionRepository.findById(retryExecId).orElseThrow();
            assertThat(afterAttempt2.getStatus()).isEqualTo(ExecutionStatus.SUCCESS);
            assertThat(afterAttempt2.getAttemptCount()).isEqualTo(2);

            // Mocked JavaMailSender was called once (attempt 1 failed in DemoFailureInjector before send)
            verify(javaMailSender).send(any(SimpleMailMessage.class));
        } finally {
            worker1.shutdown();
        }

        // 2. Retry exhaustion -> DEAD_LETTER -> manual retry
        String exhaustJobBody = """
                {
                  "name": "Always Fail Job",
                  "jobType": "SEND_EMAIL",
                  "payload": {
                    "recipientEmail": "student@example.com",
                    "subject": "Will Fail",
                    "message": "Fail test"
                  },
                  "scheduleType": "IMMEDIATE",
                  "maxRetries": 1,
                  "retryDelaySeconds": 1,
                  "demoFailureMode": "ALWAYS_FAIL"
                }
                """;

        MvcResult exhaustRes = mockMvc.perform(post("/api/jobs")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(exhaustJobBody))
                .andExpect(status().isCreated())
                .andReturn();

        long exhaustExecId = objectMapper.readTree(exhaustRes.getResponse().getContentAsString())
                .get("latestExecutionId").asLong();

        WorkerExecutionService worker2 = new WorkerExecutionService(
                new WorkerIdentity(properties),
                claimRepository,
                jobRepository,
                handlerRegistry,
                demoFailureInjector,
                properties);
        try {
            worker2.pollAndExecuteNextJob();
            jdbcTemplate.update("UPDATE job_executions SET next_retry_at = NOW() - INTERVAL '1 second' WHERE id = ?",
                    exhaustExecId);
            worker2.pollAndExecuteNextJob();
        } finally {
            worker2.shutdown();
        }

        mockMvc.perform(get("/api/executions/dead-letter").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(exhaustExecId))
                .andExpect(jsonPath("$.items[0].status").value("DEAD_LETTER"));

        mockMvc.perform(post("/api/executions/" + exhaustExecId + "/retry").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        List<JobAttempt> priorAttempts = attemptRepository.findByExecutionIdOrderByAttemptNumberAsc(exhaustExecId);
        assertThat(priorAttempts).hasSize(2);
    }

    @Test
    void abandonedLeaseIsRecoveredByWorkerRecoveryService() throws Exception {
        MockHttpSession session = loginAsAdmin();

        String body = """
                {
                  "name": "Recovery Test Job",
                  "jobType": "GENERATE_REPORT",
                  "payload": { "reportType": "STATUS_SUMMARY" },
                  "scheduleType": "IMMEDIATE",
                  "maxRetries": 2,
                  "retryDelaySeconds": 1
                }
                """;

        MvcResult res = mockMvc.perform(post("/api/jobs")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        long execId = objectMapper.readTree(res.getResponse().getContentAsString()).get("latestExecutionId").asLong();

        ClaimedExecution claimed = claimRepository.claimNextEligibleExecution("crashed-worker", 60).orElseThrow();
        assertThat(claimed.executionId()).isEqualTo(execId);

        // Simulate expired lease
        jdbcTemplate.update("UPDATE job_executions SET claim_expires_at = NOW() - INTERVAL '10 seconds' WHERE id = ?",
                execId);

        AbandonedJobRecoveryService recoveryService = new AbandonedJobRecoveryService(claimRepository);
        recoveryService.recoverExpiredLeases();

        JobExecution recovered = executionRepository.findById(execId).orElseThrow();
        assertThat(recovered.getStatus()).isEqualTo(ExecutionStatus.RETRY_WAIT);
        assertThat(recovered.getClaimedByWorkerId()).isNull();
        assertThat(recovered.getLastError()).contains("Claim lease expired");
    }

    @Test
    void csvReportGenerationPreviewAndDownloadWorkEndToEnd() throws Exception {
        MockHttpSession session = loginAsAdmin();

        String body = """
                {
                  "name": "Shipment CSV Report",
                  "jobType": "GENERATE_REPORT",
                  "payload": { "reportType": "ALL_SHIPMENTS" },
                  "scheduleType": "IMMEDIATE"
                }
                """;

        MvcResult res = mockMvc.perform(post("/api/jobs")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        long execId = objectMapper.readTree(res.getResponse().getContentAsString()).get("latestExecutionId").asLong();

        WorkerExecutionService worker = new WorkerExecutionService(
                new WorkerIdentity(properties),
                claimRepository,
                jobRepository,
                handlerRegistry,
                demoFailureInjector,
                properties);
        try {
            worker.pollAndExecuteNextJob();
        } finally {
            worker.shutdown();
        }

        MvcResult artifactsRes = mockMvc.perform(get("/api/executions/" + execId + "/artifacts").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fileName").value("shipment-report-exec-" + execId + ".csv"))
                .andReturn();

        JsonNode arr = objectMapper.readTree(artifactsRes.getResponse().getContentAsString());
        long artifactId = arr.get(0).get("id").asLong();

        mockMvc.perform(get("/api/artifacts/" + artifactId + "/preview").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.csvContent").value(org.hamcrest.Matchers.containsString("JF-TRK-10001")));

        mockMvc.perform(get("/api/artifacts/" + artifactId + "/download").session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("shipment-report-exec-" + execId + ".csv")))
                .andReturn();

        mockMvc.perform(get("/api/dashboard/stats").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successExecutions").value(1));

        verify(javaMailSender, never()).send(any(SimpleMailMessage.class));
    }
}
