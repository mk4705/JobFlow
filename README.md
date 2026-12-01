# JobFlow — Distributed Job Scheduling and Retry Management System

**JobFlow** is a full-stack **Distributed Job Scheduling and Retry Management System** built with **Java (Spring Boot 3.5.11)**, **React (Vite + Tailwind CSS)**, and **PostgreSQL**.

It allows administrators to schedule one-time and recurring background jobs, execute them safely across multiple independent worker processes using PostgreSQL row-level locking (`SELECT ... FOR UPDATE SKIP LOCKED`), track every attempt in real time, automatically retry temporary failures, inspect permanently failed jobs in a Dead-Letter Queue, and preview/download generated CSV reports.

---

## Key Features

- **Three Real Job Types:**
  - `SEND_EMAIL` — Sends emails via `JavaMailSender` with a strict recipient allowlist, hourly rate limit, and conservative SMTP retry classification.
  - `GENERATE_REPORT` — Queries `shipments` records in PostgreSQL, builds a formula-safe CSV report + JSON summary, and stores it in `job_artifacts` for in-browser preview and download.
  - `HEALTH_CHECK` — Performs SSRF-protected HTTP GET checks against an allowlisted set of public hostnames with safe redirect validation.
- **Four Scheduling Modes:** `IMMEDIATE`, `ONCE` (future timestamp), `INTERVAL` (every *N* seconds), and `DAILY` (UTC `HH:mm`), with pause/resume and schedule updates.
- **Distributed Worker Pool:** Run multiple independent worker JVMs (`worker-1`, `worker-2`, ...) with heartbeat tracking, `SKIP LOCKED` atomic claiming, bounded task timeouts, and automatic expired-lease recovery.
- **Automatic Retries & Dead-Letter Queue:** Configurable `maxRetries` and `retryDelaySeconds`, per-attempt audit logs, and manual retry from `DEAD_LETTER`.
- **Session + CSRF Security:** Stateful Spring Security HTTP sessions with BCrypt password hashing and SPA CSRF protection (`XSRF-TOKEN` / `X-XSRF-TOKEN`).

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| Backend | Java 21 target (runs on Java 21–25 LTS), Spring Boot 3.5.11, Spring Web, Spring Security, Spring Data JPA, Spring Mail, Actuator |
| Database | PostgreSQL (15–19), Flyway migrations |
| Frontend | React 18, Vite 7, Tailwind CSS 3.4, React Router 6, Axios, Lucide React, Recharts |
| Build & Tools | Maven Wrapper (`mvnw.cmd`), npm, Windows PowerShell scripts (no Docker or WSL required) |

---

## Project Structure

```text
JobFlow_ag/
├── .env.example                # Safe environment variable template (copy to .env)
├── .gitignore                  # Excludes .env, target/, node_modules/, dist/, logs
├── README.md                   # This file
├── backend/                    # Spring Boot application (API + Worker profiles)
│   ├── pom.xml
│   ├── mvnw.cmd / mvnw
│   └── src/
│       ├── main/java/com/jobflow/
│       └── main/resources/db/migration/
├── frontend/                   # React + Vite + Tailwind web dashboard
│   ├── package.json
│   ├── vite.config.js          # Dev proxy (/api, /actuator -> localhost:8080)
│   └── src/
├── scripts/                    # Windows PowerShell helpers
│   ├── init-postgres.sql       # SQL setup template for pgAdmin 4
│   ├── load-env.ps1
│   ├── start-all.ps1           # Starts API, worker-1, worker-2, and frontend
│   ├── stop-all.ps1            # Stops only JobFlow processes cleanly
│   ├── start-api.ps1
│   ├── start-worker.ps1
│   ├── start-frontend.ps1
│   └── run-backend-tests.ps1
├── docker-compose.yml          # Optional 5-service Docker stack (Postgres, API, 2 workers, Nginx UI)
└── docs/                       # Detailed team documentation
```

---

## Prerequisites (Windows — No Docker or WSL Required)

- **Java JDK 21 or newer** (tested with Java 25.0.4.1 LTS targeting Java 21 bytecode)
- **Node.js 18+ & npm** (tested with Node v24.11.1 / npm 11.6.2)
- **PostgreSQL** running locally on port `5432` (with pgAdmin 4)
- **Git**

---

## Quick Start for a New Teammate

### 1. Clone the Repository

```powershell
git clone <your-private-github-repo-url> JobFlow
cd JobFlow
```

### 2. Create PostgreSQL Databases & User in pgAdmin 4

Open **pgAdmin 4**, connect to your local PostgreSQL server, and run the SQL in [scripts/init-postgres.sql](scripts/init-postgres.sql) (replacing `CHANGE_ME_DB_PASSWORD` with your own password):

1. In the `postgres` database **Query Tool**:
   ```sql
   CREATE USER jobflow_user WITH LOGIN PASSWORD 'CHANGE_ME_DB_PASSWORD';
   ```
2. Run each `CREATE DATABASE` statement separately:
   ```sql
   CREATE DATABASE jobflow OWNER jobflow_user;
   ```
   ```sql
   CREATE DATABASE jobflow_test OWNER jobflow_user;
   ```
3. Open **Query Tool** inside `jobflow` and run:
   ```sql
   GRANT ALL ON SCHEMA public TO jobflow_user;
   ```
4. Open **Query Tool** inside `jobflow_test` and run:
   ```sql
   GRANT ALL ON SCHEMA public TO jobflow_user;
   ```

See [docs/DATABASE.md](docs/DATABASE.md) for full details.

### 3. Create Your Local `.env` File

```powershell
Copy-Item .env.example .env
```

Edit `.env` and set your own local values for:
- `DB_PASSWORD` and `TEST_DB_PASSWORD` (matching the password you set in pgAdmin 4)
- `JOBFLOW_ADMIN_EMAIL`, `JOBFLOW_ADMIN_NAME`, `JOBFLOW_ADMIN_PASSWORD`
- *(Optional)* `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `JOBFLOW_EMAIL_FROM`, `JOBFLOW_EMAIL_ALLOWLIST` if testing real emails

> **Never commit `.env` to Git.** It is already listed in `.gitignore`.

### 4. Start the Entire Application (One Command)

```powershell
.\scripts\start-all.ps1
```

This checks `.env` and PostgreSQL connectivity, starts `api` (port `8080`), `worker-1`, `worker-2`, and the React frontend (port `5173`), waits for readiness, and displays:
- **Website URL:** `http://localhost:5173`
- **Backend API:** `http://localhost:8080`

To stop all JobFlow processes cleanly:

```powershell
.\scripts\stop-all.ps1
```

### 5. Or Start Each Process Manually in Separate Terminals

```powershell
# Terminal 1: API + Scheduler (runs Flyway migrations on startup)
.\scripts\start-api.ps1

# Terminal 2: Worker 1
.\scripts\start-worker.ps1 -WorkerId worker-1

# Terminal 3: Worker 2
.\scripts\start-worker.ps1 -WorkerId worker-2

# Terminal 4: React Frontend (installs npm dependencies automatically if missing)
.\scripts\start-frontend.ps1
```

---

## Optional: Running with Docker & Docker Compose

If Docker Desktop (or Docker Engine on Linux/macOS) is installed and running, you can run the entire 5-container stack (**PostgreSQL 17**, **Spring Boot API**, **worker-1**, **worker-2**, and **React + Nginx**) without installing Java, Node.js, or PostgreSQL manually:

1. Copy `.env.example` to `.env` and set `DB_PASSWORD`, `TEST_DB_PASSWORD`, and `JOBFLOW_ADMIN_PASSWORD`:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Build and start all five containers:
   ```powershell
   docker compose up -d --build
   ```
3. Check container status and health:
   ```powershell
   docker compose ps
   ```
4. Open **`http://localhost:5173`** (or `http://localhost:<DOCKER_FRONTEND_PORT>`).
5. Stop containers (data in the `jobflow_pgdata` volume is preserved):
   ```powershell
   docker compose down
   ```

> **Note:** Containerized PostgreSQL maps to host port **`5433`** (`DOCKER_DB_PORT=5433`) so it does **not** conflict with a local Windows PostgreSQL installation on port `5432`.

---

## Importing the Backend into Spring Tools for Eclipse (STS)

1. Open **Spring Tools 4 for Eclipse**.
2. Choose **File → Import... → Maven → Existing Maven Projects**.
3. Set **Root Directory** to `<repo-path>\backend` and select `pom.xml`, then click **Finish**.
4. Ensure your Eclipse workspace uses your installed JDK 21+ (**Window → Preferences → Java → Installed JREs**).
5. To run from Eclipse, configure Environment Variables on your Run Configuration from `.env` (or start with `.\scripts\start-api.ps1` / `.\scripts\start-worker.ps1` in PowerShell, which loads `.env` automatically).

---

## Running Tests & Production Build

```powershell
# Run all 23 backend unit, WebMvc, and PostgreSQL integration tests (uses jobflow_test)
.\scripts\run-backend-tests.ps1

# Build the React frontend production bundle
cd frontend
npm install
npm run build
```

---

## Documentation Index

- [Architecture & Distributed Design](docs/ARCHITECTURE.md)
- [Database & PostgreSQL Guide](docs/DATABASE.md)
- [REST API Reference & Examples](docs/API.md)
- [Testing Guide](docs/TESTING.md)
- [Live Demo Walkthrough](docs/DEMO_GUIDE.md)
- [Beginner Learning Guide (Spring Boot + React)](docs/LEARNING_GUIDE.md)
- [Deployment & Production Hardening](docs/DEPLOYMENT.md)
- [Team Handover Guide](docs/HANDOVER.md)
- [Troubleshooting Guide](docs/TROUBLESHOOTING.md)
