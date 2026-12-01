package com.jobflow.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.dto.ArtifactDto;
import com.jobflow.dto.AttemptDto;
import com.jobflow.dto.EmailPolicyDto;
import com.jobflow.dto.ExecutionDto;
import com.jobflow.dto.JobDto;
import com.jobflow.dto.PagedResponse;
import com.jobflow.exception.InvalidStateTransitionException;
import com.jobflow.model.DemoFailureMode;
import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.Job;
import com.jobflow.model.JobArtifact;
import com.jobflow.model.JobExecution;
import com.jobflow.model.JobType;
import com.jobflow.model.ScheduleType;
import com.jobflow.model.TriggerType;
import com.jobflow.model.User;
import com.jobflow.repository.JobExecutionRepository;
import com.jobflow.security.JobFlowUserPrincipal;
import com.jobflow.security.SecurityConfig;
import com.jobflow.service.ArtifactService;
import com.jobflow.service.EmailPolicyValidator;
import com.jobflow.service.ExecutionService;
import com.jobflow.service.JobMapper;
import com.jobflow.service.JobService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
        AuthController.class,
        JobController.class,
        ExecutionController.class,
        ArtifactController.class
})
@Import(SecurityConfig.class)
class RestApiWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobFlowProperties properties;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private JobService jobService;

    @MockitoBean
    private ExecutionService executionService;

    @MockitoBean
    private ArtifactService artifactService;

    @MockitoBean
    private JobExecutionRepository executionRepository;

    @MockitoBean
    private EmailPolicyValidator emailPolicyValidator;

    @MockitoBean
    private JobMapper jobMapper;

    private JobFlowUserPrincipal adminPrincipal() {
        User user = new User();
        user.setId(1L);
        user.setEmail("admin@jobflow.local");
        user.setFullName("JobFlow Admin");
        user.setPasswordHash("hashed");
        user.setRole("ADMIN");
        return new JobFlowUserPrincipal(user);
    }

    @Test
    void unauthenticatedRequestsToProtectedEndpointsReturn401Json() throws Exception {
        mockMvc.perform(get("/api/jobs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void csrfEndpointIsPublicAndReturnsToken() throws Exception {
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void emailPolicyEndpointRequiresAuthAndReturnsConfiguredAllowlist() throws Exception {
        mockMvc.perform(get("/api/jobs/email-policy"))
                .andExpect(status().isUnauthorized());

        when(emailPolicyValidator.getEmailPolicy()).thenReturn(
                new EmailPolicyDto(List.of("alerts@example.com"), List.of("@jobflow.local"), 30));

        mockMvc.perform(get("/api/jobs/email-policy").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedAddresses[0]").value("alerts@example.com"))
                .andExpect(jsonPath("$.allowedDomains[0]").value("@jobflow.local"))
                .andExpect(jsonPath("$.maxPerHour").value(30));
    }

    @Test
    void createAndListAndManageJobsWorkThroughJobController() throws Exception {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        JobDto sampleJob = new JobDto(
                10L,
                "Daily Health Check",
                JobType.HEALTH_CHECK,
                Map.of("targetUrl", "https://example.com"),
                ScheduleType.INTERVAL,
                null,
                60,
                null,
                false,
                2,
                10,
                DemoFailureMode.NONE,
                now,
                now,
                now,
                null,
                null,
                null,
                null,
                null,
                null);

        when(jobService.createJob(any(), eq(1L))).thenReturn(sampleJob);
        when(jobService.listJobs(null, null, null, 0, 20))
                .thenReturn(new PagedResponse<>(List.of(sampleJob), 0, 20, 1, 1));
        when(jobService.getJob(10L)).thenReturn(sampleJob);
        when(jobService.updateSchedule(eq(10L), any())).thenReturn(sampleJob);
        when(jobService.pauseRecurringJob(10L)).thenReturn(sampleJob);
        when(jobService.resumeRecurringJob(10L)).thenReturn(sampleJob);

        Job jobEntity = new Job();
        jobEntity.setId(10L);
        jobEntity.setName("Daily Health Check");
        jobEntity.setJobType(JobType.HEALTH_CHECK);
        JobExecution execEntity = new JobExecution();
        execEntity.setId(99L);
        execEntity.setJob(jobEntity);
        execEntity.setStatus(ExecutionStatus.PENDING);
        execEntity.setTriggerType(TriggerType.MANUAL_RUN);
        ExecutionDto execDto = new ExecutionDto(
                99L, 10L, "Daily Health Check", JobType.HEALTH_CHECK,
                ExecutionStatus.PENDING, TriggerType.MANUAL_RUN,
                now, null, 0, 2, 3, 10, null, null, null, null, null, null, null, now, List.of());

        when(jobService.runJobNow(10L)).thenReturn(execEntity);
        when(jobMapper.toExecutionDto(execEntity, List.of())).thenReturn(execDto);

        String createBody = """
                {
                  "name": "Daily Health Check",
                  "jobType": "HEALTH_CHECK",
                  "payload": { "targetUrl": "https://example.com" },
                  "scheduleType": "INTERVAL",
                  "intervalSeconds": 60
                }
                """;

        mockMvc.perform(post("/api/jobs")
                        .with(user(adminPrincipal()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.name").value("Daily Health Check"));

        mockMvc.perform(get("/api/jobs").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(10))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/jobs/10").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));

        mockMvc.perform(put("/api/jobs/10/schedule")
                        .with(user(adminPrincipal()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduleType\":\"INTERVAL\",\"intervalSeconds\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));

        mockMvc.perform(post("/api/jobs/10/run-now")
                        .with(user(adminPrincipal()))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(99))
                .andExpect(jsonPath("$.status").value("PENDING"));

        mockMvc.perform(post("/api/jobs/10/pause").with(user(adminPrincipal())).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/jobs/10/resume").with(user(adminPrincipal())).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void executionEndpointsHandleAttemptsDeadLetterRetryAndConflict() throws Exception {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        ExecutionDto deadLetterDto = new ExecutionDto(
                55L, 10L, "Email Blast", JobType.SEND_EMAIL,
                ExecutionStatus.DEAD_LETTER, TriggerType.IMMEDIATE,
                now, null, 3, 2, 3, 10, null, null, null, now, now,
                "Moved to DEAD_LETTER", "Connection refused", now, List.of());

        when(executionService.listExecutions(ExecutionStatus.DEAD_LETTER, null, 0, 20))
                .thenReturn(new PagedResponse<>(List.of(deadLetterDto), 0, 20, 1, 1));
        when(executionService.getAttempts(55L)).thenReturn(List.of(
                new AttemptDto(1L, 55L, 1, "worker-1", now, now, 120L, false, "Connection refused", now, null)));
        when(executionService.manualRetry(55L)).thenReturn(deadLetterDto);
        when(executionService.cancelExecution(55L))
                .thenThrow(new InvalidStateTransitionException("Invalid execution status transition"));

        mockMvc.perform(get("/api/executions/dead-letter").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("DEAD_LETTER"));

        mockMvc.perform(get("/api/executions/55/attempts").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].attemptNumber").value(1))
                .andExpect(jsonPath("$[0].workerId").value("worker-1"));

        mockMvc.perform(post("/api/executions/55/retry").with(user(adminPrincipal())).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(55));

        mockMvc.perform(post("/api/executions/55/cancel").with(user(adminPrincipal())).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void artifactEndpointsSupportPreviewAndCsvDownload() throws Exception {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        String csv = "Tracking ID,Status\nJF-TRK-10001,DELIVERED\n";
        JobArtifact artifact = new JobArtifact();
        artifact.setId(7L);
        artifact.setExecutionId(55L);
        artifact.setJobId(10L);
        artifact.setFileName("shipment-report-exec-55.csv");
        artifact.setContentType("text/csv");
        artifact.setFileSizeBytes(csv.getBytes(StandardCharsets.UTF_8).length);
        artifact.setCsvContent(csv);
        artifact.setSummaryJson("{\"totalShipments\":1}");

        ArtifactDto dto = new ArtifactDto(
                7L, 55L, 10L, "shipment-report-exec-55.csv", "text/csv",
                artifact.getFileSizeBytes(), Map.of("totalShipments", 1), now);

        when(executionRepository.existsById(55L)).thenReturn(true);
        when(artifactService.listForExecution(55L)).thenReturn(List.of(dto));
        when(artifactService.getArtifactOrThrow(7L)).thenReturn(artifact);
        when(jobMapper.toArtifactDto(artifact)).thenReturn(dto);

        mockMvc.perform(get("/api/artifacts").param("executionId", "55").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fileName").value("shipment-report-exec-55.csv"));

        mockMvc.perform(get("/api/artifacts/7/preview").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("shipment-report-exec-55.csv"))
                .andExpect(jsonPath("$.csvContent").value(csv));

        mockMvc.perform(get("/api/artifacts/7/download").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("shipment-report-exec-55.csv")))
                .andExpect(content().string(csv));
    }
}
