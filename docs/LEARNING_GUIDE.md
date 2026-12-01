# JobFlow Learning Guide (For Java Students New to Spring Boot & React)

If you already know core Java and SQL, this guide maps what you know to how Spring Boot and React work in **JobFlow**.

---

## 1. How Spring Boot Works in JobFlow

In core Java, you write a `main()` method and manually wire classes with `new`. Spring Boot automates that wiring using **Dependency Injection** and annotations:

- **`@SpringBootApplication`** ([JobFlowApplication.java](../backend/src/main/java/com/jobflow/JobFlowApplication.java)): Starts the application, scans `com.jobflow.*` for components, and configures Tomcat, PostgreSQL, and Jackson automatically.
- **`@RestController` & `@RequestMapping`** (`controller/`): Turns a Java class into an HTTP API endpoint. Methods return Java records (`JobDto`, `ExecutionDto`), which Spring Boot converts to JSON automatically.
- **`@Service`** (`service/`, `scheduler/`, `worker/`): Holds business logic and database transactions (`@Transactional`).
- **`@Repository` (Spring Data JPA)** (`repository/`): Interfaces like `JobRepository extends JpaRepository<Job, Long>` generate SQL CRUD queries for you automatically—no boilerplate JDBC needed for normal queries.
- **`JdbcTemplate`** (`JobClaimRepository`, `JobSchedulerService`): Used when we need PostgreSQL-specific SQL features that JPA does not express directly, such as `SELECT ... FOR UPDATE SKIP LOCKED` and `ON CONFLICT DO NOTHING`.
- **`@Scheduled`** (`JobSchedulerService`, `WorkerExecutionService`, `WorkerHeartbeatService`): Runs a Java method automatically on a fixed delay timer.
- **`@ConditionalOnProperty` / `@ConditionalOnWebApplication`**: Decides which beans turn on in the `api` profile vs. the `worker` profile.

---

## 2. How React Works in JobFlow

React builds the UI out of reusable JavaScript functions called **components**:

- **JSX (`*.jsx`):** HTML-like syntax inside JavaScript (`<StatCard title="Active Workers" value={2} />`).
- **State (`useState`):** Stores data that changes over time (form inputs, loading spinners, fetched API lists). When state updates, React re-renders that component automatically.
- **Effects (`useEffect`):** Runs code when a page first loads (for example, fetching `GET /api/jobs` or starting a polling interval).
- **Custom Hooks (`usePolling.js`):** Reusable helper that refreshes dashboard/worker/execution data every few seconds and stops polling when you leave the page.
- **Context (`AuthContext.jsx`):** Shares the logged-in user across all pages (`Sidebar`, `Header`, `ProtectedRoute`, `CreateJobPage`) without passing props through every component manually.
- **Vite Proxy (`frontend/vite.config.js`):** In development, React runs on `http://localhost:5173` and forwards `/api/*` requests to `http://localhost:8080`, so session cookies (`JSESSIONID`) and CSRF cookies (`XSRF-TOKEN`) work seamlessly on the same origin.

---

## 3. Suggested Reading Order for New Teammates

1. [V1__init_schema.sql](../backend/src/main/resources/db/migration/V1__init_schema.sql) — See all 7 PostgreSQL tables first.
2. [JobController.java](../backend/src/main/java/com/jobflow/controller/JobController.java) & [JobService.java](../backend/src/main/java/com/jobflow/service/JobService.java) — Trace how creating a job saves to `jobs` and `job_executions`.
3. [JobSchedulerService.java](../backend/src/main/java/com/jobflow/scheduler/JobSchedulerService.java) — See how `SCHEDULED` and recurring jobs become `PENDING`.
4. [JobClaimRepository.java](../backend/src/main/java/com/jobflow/worker/JobClaimRepository.java) & [WorkerExecutionService.java](../backend/src/main/java/com/jobflow/worker/WorkerExecutionService.java) — Trace `SKIP LOCKED` claiming, timeouts, retries, and lease recovery.
5. [apiClient.js](../frontend/src/services/apiClient.js) & [CreateJobPage.jsx](../frontend/src/pages/CreateJobPage.jsx) — Trace how React sends session cookies + `X-XSRF-TOKEN` to the backend.
