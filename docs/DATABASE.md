# JobFlow Database Guide (PostgreSQL + Flyway)

JobFlow uses **PostgreSQL** with **Flyway** schema migrations (`backend/src/main/resources/db/migration/`). All timestamps are stored in UTC (`TIMESTAMPTZ`).

---

## 1. Local PostgreSQL Setup in pgAdmin 4 (New Teammates)

Do **not** modify or delete unrelated databases on your machine.

1. Open **pgAdmin 4** and connect to your local PostgreSQL server (port `5432`) as `postgres`.
2. Right-click **`postgres`** under Databases → **Query Tool**, and create the application role (replace `CHANGE_ME_DB_PASSWORD` with your own password):
   ```sql
   CREATE USER jobflow_user WITH LOGIN PASSWORD 'CHANGE_ME_DB_PASSWORD';
   ```
3. Run each `CREATE DATABASE` command separately:
   ```sql
   CREATE DATABASE jobflow OWNER jobflow_user;
   ```
   ```sql
   CREATE DATABASE jobflow_test OWNER jobflow_user;
   ```
4. Open **Query Tool** on **`jobflow`** and grant schema permissions (required on PostgreSQL 15+):
   ```sql
   GRANT ALL ON SCHEMA public TO jobflow_user;
   ```
5. Open **Query Tool** on **`jobflow_test`** and run:
   ```sql
   GRANT ALL ON SCHEMA public TO jobflow_user;
   ```
6. Copy `.env.example` to `.env` and enter your matching `DB_USERNAME`, `DB_PASSWORD`, `TEST_DB_USERNAME`, and `TEST_DB_PASSWORD`.

*(A ready-to-edit template is also saved at [scripts/init-postgres.sql](../scripts/init-postgres.sql).)*

---

## 2. Flyway Migrations

When the `api` profile starts (`spring.jpa.hibernate.ddl-auto: validate`), Flyway automatically runs pending migrations in `classpath:db/migration`:

1. **`V1__init_schema.sql`** — Creates the 7 core tables, check constraints, foreign keys, and partial indexes.
2. **`V2__seed_shipments.sql`** — Inserts 25 fictional shipment records (`JF-TRK-10001` through `JF-TRK-10025`) used by `GENERATE_REPORT` jobs.

> **Important:** The `worker` profile sets `spring.flyway.enabled=false`. Always start the `api` profile at least once against a fresh database before starting workers.

---

## 3. Database Tables

| Table | Purpose |
| --- | --- |
| `users` | Admin user accounts (`email`, BCrypt `password_hash`, `full_name`, `role`). Bootstrapped on API startup by `AdminBootstrapInitializer` if absent. |
| `workers` | Live registry of worker processes (`worker_id`, `host_name`, `process_pid`, `status`, `last_heartbeat_at`, `current_execution_id`, `completed_count`, `failed_count`). |
| `jobs` | Job definitions (`name`, `job_type`, `payload_json`, `schedule_type`, `scheduled_at`, `interval_seconds`, `daily_time`, `paused`, `max_retries`, `retry_delay_seconds`, `demo_failure_mode`, `next_run_at`). |
| `job_executions` | Individual runs of a job (`status`, `trigger_type`, `schedule_slot_key`, `scheduled_for`, `next_retry_at`, `attempt_count`, `attempt_offset`, `claimed_by_worker_id`, `claim_expires_at`, `result_summary`, `last_error`). |
| `job_attempts` | Per-attempt execution audit log (`attempt_number`, `worker_id`, `started_at`, `finished_at`, `duration_ms`, `success`, `error_message`, `next_retry_at`, `output_summary`). |
| `shipments` | Fictional logistics shipment dataset queried by `GenerateReportJobHandler`. |
| `job_artifacts` | Generated CSV report files and summary JSON (`file_name`, `content_type`, `file_size_bytes`, `csv_content`, `summary_json`). |

---

## 4. Key Indexes

- `uq_job_executions_job_slot` (`UNIQUE` on `(job_id, schedule_slot_key) WHERE schedule_slot_key IS NOT NULL`): Prevents duplicate executions for the same recurring or one-time slot.
- `idx_job_executions_claimable`: Speeds up `SELECT ... FOR UPDATE SKIP LOCKED` worker polling across `PENDING`, `RETRY_WAIT`, and `SCHEDULED`.
- `idx_job_executions_claim_expires`: Speeds up abandoned lease recovery queries (`WHERE status = 'RUNNING'`).
- `idx_jobs_due_recurring`: Speeds up scheduler polling for active `INTERVAL` and `DAILY` jobs.
