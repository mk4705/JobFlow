# JobFlow Team Handover Guide

This project is structured for a **3-member student/engineering team** taking over from the verified core application.

---

## 1. Current Verified State

- **Backend (`backend/`):** Spring Boot `3.5.11` (targeting Java `21`, tested on Java `25.0.4.1`) with Flyway + PostgreSQL `19`, session + CSRF auth, scheduler, distributed `SKIP LOCKED` workers, lease recovery, retry policy, dead-letter queue, CSV report generation, SSRF-safe health checks, and Gmail SMTP support.
- **Automated Backend Tests:** All **23** tests pass (`RestApiWebMvcTest`, unit tests, `JobFlowPostgresIntegrationTest`, and `WorkerProfileStartupTest` against `jobflow_test`).
- **Frontend (`frontend/`):** Complete React + Vite + Tailwind dashboard (`Login`, `Dashboard`, `Create Job`, `Manage Jobs`, `Job Details`, `Execution Timeline`, `CSV Preview/Download`, `Workers`, `Failed Jobs`), verified in Chrome.
- **Startup Automation (`scripts/`):** `start-all.ps1` and `stop-all.ps1` manage all 4 local processes cleanly without Docker or WSL.

---

## 2. Recommended Team Responsibilities (3 Members)

| Team Member | Suggested Ownership | Key Files |
| --- | --- | --- |
| **Member 1: Backend Core & Distributed Workers** | Scheduler, `JobClaimRepository`, retry policy, lease recovery, job handlers (`SEND_EMAIL`, `GENERATE_REPORT`, `HEALTH_CHECK`), database migrations | `backend/src/main/java/com/jobflow/worker/`, `scheduler/`, `handler/`, `retry/`, `db/migration/` |
| **Member 2: REST APIs, Security & Testing** | Controllers, DTO validation, Spring Security / CSRF, email & URL allowlists, JUnit & PostgreSQL integration tests | `backend/src/main/java/com/jobflow/controller/`, `service/`, `security/`, `backend/src/test/` |
| **Member 3: React Frontend & Deployment** | Pages, components, polling UX, Recharts dashboard, Vite build, Nginx/reverse-proxy deployment & demo presentation | `frontend/src/`, `scripts/`, `docs/` |

---

## 3. Team Git Workflow Rules

1. **Never commit secrets:** Keep `.env`, passwords, and App Passwords strictly local. Only `.env.example` (with placeholders) belongs in Git.
2. **Branch per feature:** Create a branch before editing (`git checkout -b feature/your-change`), run `.\scripts\run-backend-tests.ps1` and `npm run build`, and open a Pull Request to `main`.
3. **Database changes:** Never edit an already-applied Flyway migration (`V1__...` or `V2__...`). Always add a new versioned file (`V3__...sql`).

---

## 4. Safe Next Enhancement Ideas (Optional)

- Add role-based multi-user management (viewer vs. admin roles) instead of a single bootstrapped admin.
- Add exponential backoff (`retryDelaySeconds * 2^(attempt-1)`) as an optional retry strategy alongside fixed delay.
- Add idempotency keys or deduplication guards for external webhook/email handlers to reduce at-least-once duplicate risk further.
- Add cleanup/archival policy for old `job_executions` and `job_artifacts` rows.
