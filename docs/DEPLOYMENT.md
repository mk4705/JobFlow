# JobFlow Deployment & Production Hardening Guide

When moving JobFlow from local development to a staging or production server, apply the checklist below.

---

## 1. Environment & Security Checklist

1. **Disable Demo Mode:**
   ```env
   JOBFLOW_DEMO_MODE_ENABLED=false
   ```
   This blocks `FAIL_FIRST_1`, `FAIL_FIRST_2`, and `ALWAYS_FAIL` at both the API (`JobService`) and UI levels.
2. **Use Strong Unique Passwords & Secrets:**
   - Generate strong passwords for PostgreSQL (`DB_PASSWORD`), the admin account (`JOBFLOW_ADMIN_PASSWORD`), and SMTP credentials (`SMTP_PASSWORD`).
   - Store secrets in your host/platform secret manager or protected server environment variables—never in Git.
3. **Serve Behind HTTPS & Harden Cookies:**
   - Terminate TLS at Nginx, Caddy, or a cloud load balancer.
   - Set `server.servlet.session.cookie.secure=true` when serving over HTTPS.
   - Restrict `JOBFLOW_CORS_ALLOWED_ORIGINS` to your exact production frontend origin (or serve the built React `dist/` behind the same domain/reverse proxy so CORS is unnecessary).
4. **Tighten Allowlists:**
   - `JOBFLOW_EMAIL_ALLOWLIST`: Restrict to approved recipient addresses/domains only, and keep `JOBFLOW_EMAIL_MAX_PER_HOUR` sized safely for your SMTP quota.
   - `JOBFLOW_HEALTH_CHECK_ALLOWED_HOSTS`: Include only approved public hostnames.

---

## 2. Building Backend & Frontend Artifacts

### Backend JAR
```powershell
cd backend
.\mvnw.cmd clean package -DskipTests
```
This produces `backend/target/jobflow-backend-1.0.0.jar`.

Run **one `api` instance** and **one or more `worker` instances**:
```powershell
# API + Scheduler
java -jar backend/target/jobflow-backend-1.0.0.jar --spring.profiles.active=api

# Worker 1 (use a unique JOBFLOW_WORKER_ID per worker process)
$env:JOBFLOW_WORKER_ID="worker-1"
java -jar backend/target/jobflow-backend-1.0.0.jar --spring.profiles.active=worker

# Worker 2
$env:JOBFLOW_WORKER_ID="worker-2"
java -jar backend/target/jobflow-backend-1.0.0.jar --spring.profiles.active=worker
```

### Frontend Static Bundle
```powershell
cd frontend
npm ci
npm run build
```
Serve `frontend/dist/` from Nginx/Apache/CDN and proxy `/api/*` and `/actuator/health` to the `api` server (`localhost:8080`). Remember to configure SPA fallback routing (`try_files $uri /index.html;`) for React Router paths such as `/dashboard` or `/jobs/new`.

---

## 3. Running with Docker & Docker Compose (Local Team or Cloud VM)

JobFlow includes production-style multi-stage Dockerfiles ([backend/Dockerfile](../backend/Dockerfile), [frontend/Dockerfile](../frontend/Dockerfile)), Nginx reverse proxy config ([frontend/nginx.conf](../frontend/nginx.conf)), and [docker-compose.yml](../docker-compose.yml).

### Architecture in Docker
- **`postgres`** (`postgres:17-alpine`): Uses persistent volume `jobflow_pgdata` and exposes host port `5433` (`DOCKER_DB_PORT`) so it stays isolated from any local PostgreSQL on `5432`.
- **`api`** (`jobflow-backend:local`, profile `api`): Waits for `postgres` healthcheck, runs Flyway migrations (`V1` & `V2`), bootstraps the admin user, and exposes `/actuator/health`.
- **`worker-1` & `worker-2`** (reusing `jobflow-backend:local`, profile `worker`): Wait for `api` healthcheck (ensuring Flyway migrations complete first) and connect with unique `JOBFLOW_WORKER_ID` values.
- **`frontend`** (`jobflow-frontend:local`, Nginx): Serves the compiled Vite React bundle and proxies `/api/*` and `/actuator/health` to `http://api:8080`, preserving `JSESSIONID` session cookies, `XSRF-TOKEN` cookies, and React Router client-side routes.

### Commands
```powershell
# 1. Configure .env from .env.example (set JOBFLOW_DEMO_MODE_ENABLED=false for production)
Copy-Item .env.example .env

# 2. Build and start all 5 services
docker compose up -d --build

# 3. Inspect health and logs
docker compose ps
docker compose logs -f api worker-1 worker-2

# 4. Stop services (keeps jobflow_pgdata volume)
docker compose down
```

---

## 4. Health Checks & Monitoring

- `GET /actuator/health` returns `200 {"status":"UP"}` when the API and PostgreSQL pool are healthy (SMTP probe is intentionally disabled in `application-api.yml` so temporary mail-server hiccups do not take down API health probes).
- Monitor worker liveness via `GET /api/workers` (or PostgreSQL `workers` table) and dead-letter queue volume via `GET /api/executions/dead-letter`.
