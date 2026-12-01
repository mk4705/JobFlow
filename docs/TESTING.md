# JobFlow Testing Guide

JobFlow includes automated unit tests, Spring WebMvc controller tests, and PostgreSQL integration tests, plus a frontend production build check.

---

## 1. Running All Backend Tests

Ensure your local `.env` has `TEST_DB_URL`, `TEST_DB_USERNAME`, and `TEST_DB_PASSWORD` configured for your separate `jobflow_test` PostgreSQL database (never `jobflow`).

```powershell
.\scripts\run-backend-tests.ps1
```

This script loads `.env` into PowerShell process environment variables and runs `.\mvnw.cmd test` inside `backend/`.

---

## 2. Backend Test Suite Overview (23 Tests)

| Test Class | Scope | Uses PostgreSQL? |
| --- | --- | --- |
| `ScheduleCalculatorTest` | `IMMEDIATE`, `ONCE`, `INTERVAL`, `DAILY` calculations & missed-slot skipping | No |
| `RetryPolicyServiceTest` | `RETRY_WAIT`, retry exhaustion (`DEAD_LETTER`), `NonRetryableJobException` | No |
| `ExecutionStateMachineTest` | Valid & invalid execution lifecycle state transitions | No |
| `RestApiWebMvcTest` | Security `401`, `/api/auth/csrf`, `/api/jobs/email-policy`, `JobController`, `ExecutionController`, `ArtifactController` preview/download | No (Mocked services) |
| `JobFlowPostgresIntegrationTest` | Auth login/me/logout, job CRUD/schedule/pause/resume/cancel, concurrent `SKIP LOCKED` claiming, auto-retry, retry exhaustion + manual retry, lease recovery, CSV generation/download | Yes (`jobflow_test`) |
| `WorkerProfileStartupTest` | Booting two `worker` profile contexts (`test-worker-1`, `test-worker-2`), heartbeats, graceful `OFFLINE` shutdown | Yes (`jobflow_test`) |

### Safety Notes
- **Separate test database:** `TestDatabaseCondition` connects only to `TEST_DB_URL` (`jobflow_test`) and truncates mutable tables between integration tests (`shipments` seeded by Flyway `V2` remain intact).
- **No real emails sent:** Both `JobFlowPostgresIntegrationTest` and `WorkerProfileStartupTest` replace `JavaMailSenderImpl` / `JavaMailSender` with a Mockito mock.

---

## 3. Frontend Production Build Check

```powershell
cd frontend
npm install
npm run build
```

A successful Vite production build outputs bundled assets under `frontend/dist/`.
