# JobFlow Troubleshooting Guide

Common setup and runtime issues on Windows and how to solve them quickly.

---

## 1. `FATAL: password authentication failed for user "jobflow_user"`
- **Cause:** The password in PostgreSQL does not match `DB_PASSWORD` / `TEST_DB_PASSWORD` in `.env` (or `.env` still has `CHANGE_ME_DB_PASSWORD`).
- **Fix:**
  1. Open pgAdmin 4 → **Query Tool** on `postgres` → run:
     ```sql
     ALTER USER jobflow_user WITH LOGIN PASSWORD 'your_exact_password_from_env';
     ```
  2. Confirm `DB_USERNAME`, `DB_PASSWORD`, `TEST_DB_USERNAME`, and `TEST_DB_PASSWORD` in `.env` match and save `.env`.

## 2. Flyway Checksum / Schema Validation Error on API Startup
- **Cause:** The `jobflow` database contains tables from an older schema or modified `V1`/`V2` migration file.
- **Fix:** If `jobflow` only contains test data you can reset, run in pgAdmin 4 Query Tool on `jobflow`:
  ```sql
  DROP SCHEMA public CASCADE;
  CREATE SCHEMA public;
  GRANT ALL ON SCHEMA public TO jobflow_user;
  ```
  Then restart `.\scripts\start-api.ps1` so Flyway applies `V1` and `V2` cleanly.

## 3. Port `8080` or `5173` Already in Use
- **Cause:** A previous JobFlow process is still running.
- **Fix:** Run `.\scripts\stop-all.ps1` first. If a manually opened terminal is still running Java or Vite, press `Ctrl+C` in that terminal window.

## 4. `403 Forbidden` on `POST` / `PUT` Requests
- **Cause:** Missing or stale CSRF token (`X-XSRF-TOKEN`) or missing session cookie.
- **Fix:**
  - Always access the React app via `http://localhost:5173` (which proxies `/api` to `localhost:8080` on the same origin).
  - If testing via PowerShell or `curl`, fetch `GET /api/auth/csrf` first, include the session cookie jar, and refresh the CSRF token after `POST /api/auth/login`.

## 5. `SEND_EMAIL` Rejected with Allowlist Error (`400 Bad Request`)
- **Cause:** Recipient is not in `JOBFLOW_EMAIL_ALLOWLIST`.
- **Fix:** Add the permitted email address (e.g. `teammate@example.com`) or domain (e.g. `@example.com`) to `JOBFLOW_EMAIL_ALLOWLIST` in `.env` (comma-separated) and restart `api` and both workers (`.\scripts\stop-all.ps1` then `.\scripts\start-all.ps1`).

## 6. Gmail SMTP Authentication Fails (`MailAuthenticationException`)
- **Cause:** Gmail requires a **16-character App Password** (with 2-Step Verification enabled on the Google account), not your normal Gmail login password.
- **Fix:** Generate an App Password in Google Account Security settings, put it in `SMTP_PASSWORD` in `.env` (with `SMTP_HOST=smtp.gmail.com`, `SMTP_PORT=587`, `SMTP_AUTH=true`, `SMTP_STARTTLS=true`), and restart `api` and workers.

## 7. `HEALTH_CHECK` Blocked (`400` or `NonRetryableJobException`)
- **Cause:** Target hostname is not in `JOBFLOW_HEALTH_CHECK_ALLOWED_HOSTS` or resolves to `localhost`/private/cloud-metadata IP (blocked by `UrlSafetyValidator`).
- **Fix:** Use an approved public `http://` or `https://` hostname listed in `JOBFLOW_HEALTH_CHECK_ALLOWED_HOSTS` in `.env`.

## 8. Integration Tests Skipped (`7 skipped`)
- **Cause:** `TEST_DB_PASSWORD` in `.env` is missing or still `CHANGE_ME_DB_PASSWORD`.
- **Fix:** Set `TEST_DB_URL=jdbc:postgresql://localhost:5432/jobflow_test`, `TEST_DB_USERNAME`, and `TEST_DB_PASSWORD` in `.env`, ensure `jobflow_test` exists, and re-run `.\scripts\run-backend-tests.ps1`.
