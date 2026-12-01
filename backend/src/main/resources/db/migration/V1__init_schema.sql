-- =============================================================================
-- JobFlow Initial Database Schema (PostgreSQL + Flyway)
-- Stores all timestamps in UTC (TIMESTAMPTZ).
-- =============================================================================

CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    role            VARCHAR(50)  NOT NULL DEFAULT 'ADMIN',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE workers (
    worker_id             VARCHAR(100) PRIMARY KEY,
    host_name             VARCHAR(255) NOT NULL,
    process_pid           BIGINT,
    status                VARCHAR(30)  NOT NULL DEFAULT 'ONLINE',
    last_heartbeat_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    current_execution_id  BIGINT,
    completed_count       BIGINT       NOT NULL DEFAULT 0,
    failed_count          BIGINT       NOT NULL DEFAULT 0,
    started_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE jobs (
    id                   BIGSERIAL PRIMARY KEY,
    name                 VARCHAR(200) NOT NULL,
    job_type             VARCHAR(50)  NOT NULL,
    payload_json         TEXT         NOT NULL,
    schedule_type        VARCHAR(30)  NOT NULL,
    scheduled_at         TIMESTAMPTZ,
    interval_seconds     INTEGER,
    daily_time           VARCHAR(8),
    paused               BOOLEAN      NOT NULL DEFAULT FALSE,
    max_retries          INTEGER      NOT NULL DEFAULT 2,
    retry_delay_seconds  INTEGER      NOT NULL DEFAULT 10,
    demo_failure_mode    VARCHAR(30)  NOT NULL DEFAULT 'NONE',
    next_run_at          TIMESTAMPTZ,
    created_by           BIGINT       REFERENCES users(id) ON DELETE SET NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_jobs_type CHECK (job_type IN ('SEND_EMAIL', 'GENERATE_REPORT', 'HEALTH_CHECK')),
    CONSTRAINT chk_jobs_schedule CHECK (schedule_type IN ('IMMEDIATE', 'ONCE', 'INTERVAL', 'DAILY')),
    CONSTRAINT chk_jobs_max_retries CHECK (max_retries >= 0 AND max_retries <= 20),
    CONSTRAINT chk_jobs_retry_delay CHECK (retry_delay_seconds >= 1 AND retry_delay_seconds <= 86400),
    CONSTRAINT chk_jobs_demo_mode CHECK (demo_failure_mode IN ('NONE', 'FAIL_FIRST_1', 'FAIL_FIRST_2', 'ALWAYS_FAIL'))
);

CREATE TABLE job_executions (
    id                    BIGSERIAL PRIMARY KEY,
    job_id                BIGINT       NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    status                VARCHAR(30)  NOT NULL,
    trigger_type          VARCHAR(30)  NOT NULL DEFAULT 'SCHEDULE',
    schedule_slot_key     VARCHAR(120),
    scheduled_for         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    next_retry_at         TIMESTAMPTZ,
    attempt_count         INTEGER      NOT NULL DEFAULT 0,
    attempt_offset        INTEGER      NOT NULL DEFAULT 0,
    max_retries           INTEGER      NOT NULL DEFAULT 2,
    retry_delay_seconds   INTEGER      NOT NULL DEFAULT 10,
    claimed_by_worker_id  VARCHAR(100),
    claimed_at            TIMESTAMPTZ,
    claim_expires_at      TIMESTAMPTZ,
    started_at            TIMESTAMPTZ,
    finished_at           TIMESTAMPTZ,
    result_summary        TEXT,
    last_error            TEXT,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_exec_status CHECK (
        status IN ('SCHEDULED', 'PENDING', 'RUNNING', 'RETRY_WAIT', 'SUCCESS', 'DEAD_LETTER', 'CANCELLED')
    ),
    CONSTRAINT chk_exec_trigger CHECK (
        trigger_type IN ('IMMEDIATE', 'SCHEDULE', 'MANUAL_RUN', 'MANUAL_RETRY')
    )
);

CREATE TABLE job_attempts (
    id              BIGSERIAL PRIMARY KEY,
    execution_id    BIGINT       NOT NULL REFERENCES job_executions(id) ON DELETE CASCADE,
    attempt_number  INTEGER      NOT NULL,
    worker_id       VARCHAR(100) NOT NULL,
    started_at      TIMESTAMPTZ  NOT NULL,
    finished_at     TIMESTAMPTZ,
    duration_ms     BIGINT,
    success         BOOLEAN,
    error_message   TEXT,
    next_retry_at   TIMESTAMPTZ,
    output_summary  TEXT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE shipments (
    id                BIGSERIAL PRIMARY KEY,
    tracking_id       VARCHAR(64)    NOT NULL UNIQUE,
    origin_city       VARCHAR(120)   NOT NULL,
    destination_city  VARCHAR(120)   NOT NULL,
    status            VARCHAR(40)    NOT NULL,
    weight_kg         NUMERIC(10, 2) NOT NULL,
    carrier_service   VARCHAR(80)    NOT NULL,
    shipped_at        TIMESTAMPTZ    NOT NULL,
    delivered_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE TABLE job_artifacts (
    id               BIGSERIAL PRIMARY KEY,
    execution_id     BIGINT       NOT NULL REFERENCES job_executions(id) ON DELETE CASCADE,
    job_id           BIGINT       NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    file_name        VARCHAR(255) NOT NULL,
    content_type     VARCHAR(120) NOT NULL DEFAULT 'text/csv',
    file_size_bytes  BIGINT       NOT NULL,
    csv_content      TEXT         NOT NULL,
    summary_json     TEXT         NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Indexes for efficient scheduling, claiming, retry lookup, and reporting
CREATE INDEX idx_jobs_due_recurring
    ON jobs (paused, schedule_type, next_run_at)
    WHERE paused = FALSE AND schedule_type IN ('INTERVAL', 'DAILY');

CREATE UNIQUE INDEX uq_job_executions_job_slot
    ON job_executions (job_id, schedule_slot_key)
    WHERE schedule_slot_key IS NOT NULL;

CREATE INDEX idx_job_executions_claimable
    ON job_executions (status, next_retry_at, scheduled_for, id)
    WHERE status IN ('PENDING', 'RETRY_WAIT', 'SCHEDULED');

CREATE INDEX idx_job_executions_claim_expires
    ON job_executions (status, claim_expires_at)
    WHERE status = 'RUNNING';

CREATE INDEX idx_job_executions_job_created
    ON job_executions (job_id, created_at DESC);

CREATE INDEX idx_job_executions_status_created
    ON job_executions (status, created_at DESC);

CREATE INDEX idx_job_attempts_execution_attempt
    ON job_attempts (execution_id, attempt_number ASC);

CREATE INDEX idx_job_artifacts_execution
    ON job_artifacts (execution_id);

CREATE INDEX idx_shipments_shipped_at
    ON shipments (shipped_at DESC);

CREATE INDEX idx_shipments_status
    ON shipments (status);
