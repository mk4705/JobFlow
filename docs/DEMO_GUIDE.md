# JobFlow Live Demo Guide

Follow this 5–10 minute walkthrough to demonstrate all core JobFlow capabilities cleanly.

---

## 1. Before You Present

1. Ensure PostgreSQL is running locally on port `5432`.
2. Ensure your `.env` file has `JOBFLOW_DEMO_MODE_ENABLED=true`.
3. Start everything with:
   ```powershell
   .\scripts\start-all.ps1
   ```
4. Open `http://localhost:5173` in your browser and sign in with your admin email and password from `.env`.

---

## 2. Step-by-Step Demo Script

### Step 1: Show Two Independent Workers Online
- Open **Workers** in the left sidebar.
- Point out `worker-1` and `worker-2`, both showing `ONLINE`, their distinct OS process IDs (`processPid`), and live heartbeats updating every few seconds.

### Step 2: Run an Immediate CSV Report (`GENERATE_REPORT`)
- Click **Create Job**.
- Select **Generate CSV Report**, enter name `Demo Shipment Audit`, keep `All Shipments`, select **Run immediately**, and click **Create Job**.
- Click **Track Execution #...** on the green banner.
- Show which worker claimed it, click **Preview Table** to inspect the 25 shipment rows in the browser, and click **Download CSV** to open the exported `.csv` file.

### Step 3: Run a Safe Public Website Health Check (`HEALTH_CHECK`)
- Click **Create Job** → **Website Health Check**.
- Enter name `Example.com Uptime Check`, URL `https://example.com`, **Run immediately**, and submit.
- Open the execution timeline to show `HTTP 200 from https://example.com in ... ms`.
- *(Optional SSRF demo)* Show that entering `http://localhost:8080` is immediately rejected by `UrlSafetyValidator`.

### Step 4: Demonstrate Automatic Retry (`FAIL_FIRST_1`)
- Click **Create Job** → **Generate CSV Report**.
- Name it `Demo Auto-Retry Report`, set **Max Retries** = `2`, **Retry Delay** = `2` seconds, and under **Demonstration Failure Injection** choose **Fail first attempt**.
- Open **Track Execution #...** and watch the **Attempt Timeline**:
  - Attempt `#1` fails with `Demo failure injected on attempt 1 of cycle (FAIL_FIRST_1)` and transitions to `RETRY_WAIT`.
  - After 2 seconds, Attempt `#2` is claimed by a worker and finishes with `SUCCESS`.

### Step 5: Demonstrate Dead-Letter Queue & Manual Retry (`ALWAYS_FAIL`)
- Click **Create Job** → **Generate CSV Report**.
- Name it `Demo Dead-Letter Test`, set **Max Retries** = `1`, **Retry Delay** = `1` second, and choose **Always fail**.
- Wait ~3 seconds, then open **Failed Jobs** in the sidebar.
- Show the execution listed in `DEAD_LETTER` with its error message and `2 / 2` attempts.
- Click **Manual Retry** → confirm → open **History** to show prior attempts are preserved while a new retry cycle begins.

### Step 6: Clean Up Recurring Demo Jobs
- If you created an `INTERVAL` recurring job during the demo, open **Manage Jobs** and click **Pause** when finished so it does not keep adding executions in the background.
- When done presenting, run `.\scripts\stop-all.ps1`.
