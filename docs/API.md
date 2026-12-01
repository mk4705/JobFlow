# JobFlow REST API Reference

Base URL in local development: `http://localhost:8080` (proxied automatically by Vite from `http://localhost:5173/api/...`).

All `/api/**` endpoints except `/api/auth/csrf`, `/api/auth/login`, `/api/auth/logout`, and `/actuator/health` require an authenticated HTTP session cookie (`JSESSIONID`).

All mutating requests (`POST`, `PUT`, `DELETE`) also require the `X-XSRF-TOKEN` header matching either the `XSRF-TOKEN` cookie or the token returned by `GET /api/auth/csrf`.

---

## 1. Authentication (`/api/auth`)

### `GET /api/auth/csrf`
Issues the `XSRF-TOKEN` cookie and returns the token in JSON:
```json
{
  "token": "example-csrf-token"
}
```

### `POST /api/auth/login`
Request:
```json
{
  "email": "admin@jobflow.local",
  "password": "CHANGE_ME_ADMIN_PASSWORD"
}
```
Response (`200 OK`):
```json
{
  "id": 1,
  "email": "admin@jobflow.local",
  "fullName": "JobFlow Admin",
  "role": "ADMIN",
  "demoModeEnabled": true
}
```

### `GET /api/auth/me`
Returns the current authenticated `UserDto` (`200 OK`), or `401 Unauthorized` when not signed in.

### `POST /api/auth/logout`
Invalidates the HTTP session (`200 OK`).

---

## 2. Dashboard & Workers

### `GET /api/dashboard/stats`
Returns counts for jobs, execution states, workers, success rate, chart series, and the 10 most recent executions.

### `GET /api/workers`
Refreshes stale worker heartbeats and returns all registered workers (`workerId`, `hostName`, `processPid`, `status`, `lastHeartbeatAt`, `currentExecutionId`, `completedCount`, `failedCount`, `startedAt`).

---

## 3. Jobs (`/api/jobs`)

### `GET /api/jobs/email-policy`
Returns non-secret email allowlist policy from environment config (`allowedAddresses`, `allowedDomains`, `maxPerHour`).

### `GET /api/jobs?search=&jobType=&paused=&page=0&size=20`
Returns a paginated list (`PagedResponse<JobDto>`) filtered by optional job name substring, `JobType`, and `paused` flag.

### `GET /api/jobs/{id}`
Returns a single `JobDto`.

### `POST /api/jobs` — Actual Input & Output Examples for All 3 Job Types

#### Example A: `GENERATE_REPORT`
Request:
```json
{
  "name": "All Shipments Audit CSV",
  "jobType": "GENERATE_REPORT",
  "payload": {
    "reportType": "ALL_SHIPMENTS",
    "startDate": "2026-11-01",
    "endDate": "2026-12-31"
  },
  "scheduleType": "IMMEDIATE",
  "maxRetries": 2,
  "retryDelaySeconds": 5,
  "demoFailureMode": "NONE"
}
```
Supported `reportType` values: `ALL_SHIPMENTS`, `STATUS_SUMMARY`, `DELAYED_AND_EXCEPTIONS` (`startDate` and `endDate` are optional `YYYY-MM-DD`).

Response (`201 Created`):
```json
{
  "id": 6,
  "name": "All Shipments Audit CSV",
  "jobType": "GENERATE_REPORT",
  "payload": {
    "reportType": "ALL_SHIPMENTS",
    "startDate": "2026-11-01",
    "endDate": "2026-12-31"
  },
  "scheduleType": "IMMEDIATE",
  "paused": false,
  "maxRetries": 2,
  "retryDelaySeconds": 5,
  "demoFailureMode": "NONE",
  "latestExecutionId": 6,
  "latestStatus": "PENDING"
}
```
Execution output summary when completed:
`Generated CSV report 'shipment-report-exec-6.csv' (25 shipment(s), total weight 191.25 kg)`

#### Example B: `HEALTH_CHECK`
Request:
```json
{
  "name": "Example.com Uptime Check",
  "jobType": "HEALTH_CHECK",
  "payload": {
    "targetUrl": "https://example.com"
  },
  "scheduleType": "INTERVAL",
  "intervalSeconds": 60,
  "maxRetries": 2,
  "retryDelaySeconds": 10
}
```
Execution output summary when completed:
`HTTP 200 from https://example.com in 75 ms at 2026-12-01T09:24:00.774946800Z`

#### Example C: `SEND_EMAIL`
Request (recipient must match `JOBFLOW_EMAIL_ALLOWLIST`):
```json
{
  "name": "Daily Operations Alert",
  "jobType": "SEND_EMAIL",
  "payload": {
    "recipientEmail": "alerts@example.com",
    "subject": "JobFlow Scheduled Notification",
    "message": "Daily background job check completed."
  },
  "scheduleType": "DAILY",
  "dailyTime": "09:30",
  "maxRetries": 1,
  "retryDelaySeconds": 10
}
```
Execution output summary when completed:
`Email delivered to SMTP server for recipient 'alerts@example.com' with subject 'JobFlow Scheduled Notification'`

### `PUT /api/jobs/{id}/schedule`
Updates schedule (`ONCE`, `INTERVAL`, or `DAILY`) and optional `maxRetries` / `retryDelaySeconds`.

### `POST /api/jobs/{id}/run-now`
Creates a new `PENDING` execution (`TriggerType.MANUAL_RUN`) and returns `201 Created` (`ExecutionDto`).

### `POST /api/jobs/{id}/pause` & `POST /api/jobs/{id}/resume`
Pauses or resumes an `INTERVAL` or `DAILY` recurring job.

### `GET /api/jobs/{id}/executions?status=&page=0&size=20`
Lists paginated executions belonging to job `{id}`.

---

## 4. Executions & Artifacts

- `GET /api/executions?status=&jobId=&page=0&size=20` — Paginated execution list.
- `GET /api/executions/dead-letter?jobId=&page=0&size=20` — Permanently failed (`DEAD_LETTER`) executions.
- `GET /api/executions/{id}` — Execution details including `artifacts`.
- `GET /api/executions/{id}/attempts` — Ordered list of `AttemptDto` records.
- `POST /api/executions/{id}/cancel` — Cancels `SCHEDULED`, `PENDING`, or `RETRY_WAIT` execution.
- `POST /api/executions/{id}/retry` — Re-queues `DEAD_LETTER` execution to `PENDING` (`MANUAL_RETRY`), preserving previous attempt rows.
- `GET /api/executions/{id}/artifacts` — Lists artifacts for an execution.
- `GET /api/artifacts?executionId={id}` — Lists artifacts for an execution.
- `GET /api/artifacts/{id}` — Artifact metadata (`ArtifactDto`).
- `GET /api/artifacts/{id}/preview` — Metadata + `csvContent` (`ArtifactPreviewDto`).
- `GET /api/artifacts/{id}/download` — Downloads raw CSV file (`Content-Type: text/csv;charset=UTF-8`, `Content-Disposition: attachment`).

---

## 5. Error Format

All error responses from `GlobalExceptionHandler` and `SecurityConfig` return consistent JSON:
```json
{
  "timestamp": "2026-12-01T10:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "fieldErrors": {
    "name": "Job name is required"
  }
}
```
