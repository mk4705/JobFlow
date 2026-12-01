package com.jobflow.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobflow.JobFlowApplication;
import com.jobflow.model.WorkerNode;
import com.jobflow.model.WorkerStatus;
import com.jobflow.repository.WorkerNodeRepository;
import com.jobflow.worker.AbandonedJobRecoveryService;
import com.jobflow.worker.WorkerExecutionService;
import com.jobflow.worker.WorkerHeartbeatService;
import com.jobflow.worker.WorkerIdentity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.mockito.Mockito;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Verifies the {@code worker} profile boots cleanly without servlet web dependencies and
 * registers unique worker heartbeats in PostgreSQL {@code jobflow_test}.
 */
@EnabledIf("com.jobflow.integration.TestDatabaseCondition#isConfigured")
class WorkerProfileStartupTest {

    @Test
    void workerProfileStartsRegistersHeartbeatAndSupportsUniqueWorkerIds() {
        String url = TestDatabaseCondition.resolve("TEST_DB_URL", "jdbc:postgresql://localhost:5432/jobflow_test");
        String user = TestDatabaseCondition.resolve("TEST_DB_USERNAME", "jobflow_user");
        String password = TestDatabaseCondition.resolve("TEST_DB_PASSWORD", "");

        Flyway.configure()
                .dataSource(url, user, password)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .load()
                .migrate();

        try (ConfigurableApplicationContext ctx1 = new SpringApplicationBuilder(JobFlowApplication.class)
                .profiles("worker")
                .web(WebApplicationType.NONE)
                .initializers(ctx -> ctx.getBeanFactory().registerSingleton(
                        "mailSender", Mockito.mock(JavaMailSender.class)))
                .run(
                        "--spring.datasource.url=" + url,
                        "--spring.datasource.username=" + user,
                        "--spring.datasource.password=" + password,
                        "--jobflow.worker.worker-id=test-worker-1",
                        "--jobflow.worker.poll-interval-ms=60000",
                        "--jobflow.worker.heartbeat-interval-ms=60000",
                        "--jobflow.worker.recovery-poll-interval-ms=60000");
             ConfigurableApplicationContext ctx2 = new SpringApplicationBuilder(JobFlowApplication.class)
                     .profiles("worker")
                     .web(WebApplicationType.NONE)
                     .initializers(ctx -> ctx.getBeanFactory().registerSingleton(
                             "mailSender", Mockito.mock(JavaMailSender.class)))
                     .run(
                             "--spring.datasource.url=" + url,
                             "--spring.datasource.username=" + user,
                             "--spring.datasource.password=" + password,
                             "--jobflow.worker.worker-id=test-worker-2",
                             "--jobflow.worker.poll-interval-ms=60000",
                             "--jobflow.worker.heartbeat-interval-ms=60000",
                             "--jobflow.worker.recovery-poll-interval-ms=60000")) {

            assertThat(ctx1.getBean(WorkerIdentity.class).getWorkerId()).isEqualTo("test-worker-1");
            assertThat(ctx2.getBean(WorkerIdentity.class).getWorkerId()).isEqualTo("test-worker-2");
            assertThat(ctx1.getBean(WorkerHeartbeatService.class)).isNotNull();
            assertThat(ctx1.getBean(WorkerExecutionService.class)).isNotNull();
            assertThat(ctx1.getBean(AbandonedJobRecoveryService.class)).isNotNull();
            assertThat(ctx1.getBean(JavaMailSender.class)).isNotNull();

            WorkerNodeRepository workerRepo = ctx1.getBean(WorkerNodeRepository.class);
            WorkerNode w1 = workerRepo.findById("test-worker-1").orElseThrow();
            WorkerNode w2 = workerRepo.findById("test-worker-2").orElseThrow();
            assertThat(w1.getStatus()).isEqualTo(WorkerStatus.ONLINE);
            assertThat(w2.getStatus()).isEqualTo(WorkerStatus.ONLINE);
        }
    }
}
