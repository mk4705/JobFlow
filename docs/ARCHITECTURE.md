# JobFlow Architecture

## High-Level System Design

JobFlow separates the **control plane (`api` profile)** from the **execution plane (`worker` profile)** using **PostgreSQL** as the shared transactional coordination layer—no external message broker (like RabbitMQ or Kafka) is required.

```mermaid
flowchart LR
    UI["React SPA (Vite :5173)"] -->|"HTTP + Session Cookie + X-XSRF-TOKEN"| API["Spring Boot API (:8080, profile: api)"]
    API -->|"JobSchedulerService (3s poll)"| DB[("PostgreSQL (jobflow)")]
    API -->|"REST Queries / Controls"| DB
    W1["Worker 1 (profile: worker)"] -->|"SKIP LOCKED Claim + Heartbeat"| DB
    W2["Worker 2 (profile: worker)"] -->|"SKIP LOCKED Claim + Heartbeat"| DB
    W1 -->|"SMTP / HTTP / CSV Artifact"| EXT["External SMTP / Public HTTP / DB"]
    W2 -->|"SMTP / HTTP / CSV Artifact"| EXT
```

---

## Dual-Profile Spring Boot Architecture

The same Java codebase (`backend/`) runs in two Spring profiles:

1. **`api` profile** ([application-api.yml](../backend/src/main/resources/application-api.yml))
   - Starts embedded Tomcat on port `8080`.
   - Enables Spring Security (`SecurityConfig`), REST controllers (`@ConditionalOnWebApplication(SERVLET)`), Flyway migrations, `AdminBootstrapInitializer`, and `JobSchedulerService`.
   - Sets `jobflow.worker.enabled=false`.
2. **`worker` profile** ([application-worker.yml](../backend/src/main/resources/application-worker.yml))
   - Runs with `spring.main.web-application-type: none` (no Tomcat port, no web controllers).
   - Disables Flyway (`spring.flyway.enabled=false`) and scheduler (`jobflow.scheduler.enabled=false`).
   - Enables `WorkerExecutionService`, `WorkerHeartbeatService`, and `AbandonedJobRecoveryService`.
   - Multiple workers (`worker-1`, `worker-2`, ...) can run simultaneously on the same machine or different machines against the same PostgreSQL database.

---

## Scheduling & Deduplication

`JobSchedulerService` runs on the `api` profile every `3000 ms` (`JOBFLOW_SCHEDULER_POLL_MS`):
1. **Promotes due one-time jobs:** Updates `job_executions` where `status = 'SCHEDULED'` and `scheduled_for <= NOW()` to `PENDING`.
2. **Materializes recurring jobs (`INTERVAL` and `DAILY`):** Queries active (`paused = false`) recurring jobs where `next_run_at <= NOW()`.
   - Inserts a new `PENDING` execution with a deterministic `schedule_slot_key` (for example `INTERVAL:2026-12-01T10:00:00Z`).
   - Uses `INSERT ... ON CONFLICT (job_id, schedule_slot_key) DO NOTHING` backed by partial unique index `uq_job_executions_job_slot`, preventing duplicate slot creation.
   - Advances `next_run_at` to the next future slot (`ScheduleCalculator.computeNextRecurringRun`), skipping missed past intervals so restarts do not flood catch-up runs.

---

## Concurrent Job Claiming & Lease Ownership

In `JobClaimRepository`:
1. **Atomic Claim (`claimNextEligibleExecution`):**
   ```sql
   WITH next_job AS (
       SELECT id FROM job_executions
       WHERE status = 'PENDING'
          OR (status = 'RETRY_WAIT' AND next_retry_at IS NOT NULL AND next_retry_at <= NOW())
          OR (status = 'SCHEDULED' AND scheduled_for <= NOW())
       ORDER BY COALESCE(next_retry_at, scheduled_for, created_at) ASC, id ASC
       FOR UPDATE SKIP LOCKED
       LIMIT 1
   )
   UPDATE job_executions ... SET status = 'RUNNING', claimed_by_worker_id = ?, claim_expires_at = NOW() + lease ...
   ```
   - `FOR UPDATE SKIP LOCKED` ensures two concurrent workers (`worker-1` and `worker-2`) never claim the same row.
   - The DB transaction **commits immediately after claiming**, so no database lock or connection is held while running external HTTP calls or SMTP sends.
2. **Bounded Execution Outside Transactions:**
   - `WorkerExecutionService` submits the job handler to a single-thread executor and waits up to `JOBFLOW_WORKER_TASK_TIMEOUT_SECONDS` (default `45s`).
3. **Ownership-Verified Updates:**
   - `markAttemptSuccess` and `markAttemptFailure` include `WHERE id = ? AND status = 'RUNNING' AND claimed_by_worker_id = ?` so a slow worker whose lease already expired cannot overwrite a newer worker's state.

---

## Execution Lifecycle State Machine

`ExecutionStateMachine` enforces valid transitions:
- `SCHEDULED` → `PENDING`, `RUNNING`, `CANCELLED`
- `PENDING` → `RUNNING`, `CANCELLED`
- `RETRY_WAIT` → `RUNNING`, `CANCELLED`
- `RUNNING` → `SUCCESS`, `RETRY_WAIT`, `DEAD_LETTER`
- `DEAD_LETTER` → `PENDING` (via Manual Retry, preserving prior `job_attempts` using `attempt_offset`)
- `SUCCESS` and `CANCELLED` are terminal states.

---

## Important Limitations & Distributed Systems Trade-offs

1. **At-Least-Once Execution Semantics (Possible Duplicate External Side Effects):**
   - If a worker sends an email or calls an external HTTP endpoint and then **crashes**, loses DB connectivity, or exceeds `claim_expires_at` (`JOBFLOW_WORKER_CLAIM_LEASE_SECONDS`, default `60s`) before committing `SUCCESS`, `AbandonedJobRecoveryService` will recover the expired `RUNNING` lease and re-queue the job.
   - A second worker may then re-execute the task, which can cause **duplicate external side effects** (for example, a second email or second HTTP request).
   - For `SEND_EMAIL`, `SendEmailJobHandler` mitigates ambiguous SMTP timeouts (`SocketTimeoutException` after handshake) by throwing `NonRetryableJobException` instead of auto-retrying, leaving recovery to manual operator inspection.
2. **Single Scheduler Instance Assumed for `api`:**
   - While `uq_job_executions_job_slot` prevents duplicate `job_executions` rows for the same timestamp slot, running multiple `api` instances simultaneously without leader election is not formally tested; run a single `api` instance + multiple `worker` instances for local/small deployments.
3. **Polling-Based UI & Workers:**
   - Workers poll PostgreSQL (`2000 ms` default) and the React UI polls API endpoints (`3000–4500 ms`), trading sub-second WebSocket latency for simplicity and reliability.
4. **CSV Artifacts Stored in PostgreSQL:**
   - Storing CSV text in `job_artifacts` avoids needing shared network storage between workers and the API, but is best suited for small-to-medium reports rather than multi-hundred-megabyte exports.
