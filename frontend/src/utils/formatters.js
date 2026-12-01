export function formatDateTime(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}

export function formatUtcTime(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toISOString().replace('T', ' ').slice(0, 19) + ' UTC';
}

export function formatRelativeTime(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  const diffSec = Math.round((Date.now() - date.getTime()) / 1000);
  if (Math.abs(diffSec) < 5) return 'just now';
  if (diffSec > 0) {
    if (diffSec < 60) return `${diffSec}s ago`;
    if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
    if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
    return `${Math.floor(diffSec / 86400)}d ago`;
  }
  const abs = Math.abs(diffSec);
  if (abs < 60) return `in ${abs}s`;
  if (abs < 3600) return `in ${Math.floor(abs / 60)}m`;
  if (abs < 86400) return `in ${Math.floor(abs / 3600)}h`;
  return `in ${Math.floor(abs / 86400)}d`;
}

export function formatDuration(ms) {
  if (ms === null || ms === undefined) return '—';
  if (ms < 1000) return `${ms} ms`;
  const seconds = ms / 1000;
  if (seconds < 60) return `${seconds.toFixed(2)} s`;
  const mins = Math.floor(seconds / 60);
  const rem = Math.round(seconds % 60);
  return `${mins}m ${rem}s`;
}

export function formatBytes(bytes) {
  if (bytes === null || bytes === undefined) return '—';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

/**
 * Converts an HTML <input type="datetime-local"> value (in browser local time)
 * to a UTC ISO-8601 string required by Spring Boot Instant fields.
 */
export function localInputToUtcIso(localValue) {
  if (!localValue) return null;
  const parsed = new Date(localValue);
  if (Number.isNaN(parsed.getTime())) return null;
  return parsed.toISOString();
}

/**
 * Converts a UTC ISO-8601 timestamp into the YYYY-MM-DDTHH:mm format expected
 * by HTML <input type="datetime-local">.
 */
export function utcIsoToLocalInput(isoValue) {
  if (!isoValue) return '';
  const date = new Date(isoValue);
  if (Number.isNaN(date.getTime())) return '';
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

export function defaultFutureLocalInput(minutesAhead = 5) {
  const future = new Date(Date.now() + minutesAhead * 60 * 1000);
  return utcIsoToLocalInput(future.toISOString());
}

/**
 * Parses CSV text (including quoted fields and escaped quotes) into an array of row arrays.
 */
export function parseCsvRows(csvText) {
  if (!csvText) return [];
  const rows = [];
  let row = [];
  let field = '';
  let inQuotes = false;

  for (let i = 0; i < csvText.length; i += 1) {
    const char = csvText[i];
    const next = csvText[i + 1];

    if (inQuotes) {
      if (char === '"' && next === '"') {
        field += '"';
        i += 1;
      } else if (char === '"') {
        inQuotes = false;
      } else {
        field += char;
      }
    } else if (char === '"') {
      inQuotes = true;
    } else if (char === ',') {
      row.push(field);
      field = '';
    } else if (char === '\r' && next === '\n') {
      row.push(field);
      rows.push(row);
      row = [];
      field = '';
      i += 1;
    } else if (char === '\n' || char === '\r') {
      row.push(field);
      rows.push(row);
      row = [];
      field = '';
    } else {
      field += char;
    }
  }

  if (field.length > 0 || row.length > 0) {
    row.push(field);
    rows.push(row);
  }

  return rows;
}

export const JOB_TYPE_LABELS = {
  SEND_EMAIL: 'Send Email',
  GENERATE_REPORT: 'Generate CSV Report',
  HEALTH_CHECK: 'Website Health Check',
};

export const SCHEDULE_TYPE_LABELS = {
  IMMEDIATE: 'Immediate',
  ONCE: 'One-Time',
  INTERVAL: 'Interval',
  DAILY: 'Daily (UTC)',
};

export const DEMO_FAILURE_LABELS = {
  NONE: 'Normal execution',
  FAIL_FIRST_1: 'Fail first attempt',
  FAIL_FIRST_2: 'Fail first two attempts',
  ALWAYS_FAIL: 'Always fail (Dead-Letter test)',
};

export function describeSchedule(job) {
  if (!job) return '—';
  switch (job.scheduleType) {
    case 'IMMEDIATE':
      return 'Run immediately';
    case 'ONCE':
      return `Once at ${formatDateTime(job.scheduledAt)}`;
    case 'INTERVAL':
      return `Every ${job.intervalSeconds}s`;
    case 'DAILY':
      return `Daily at ${job.dailyTime} UTC`;
    default:
      return job.scheduleType;
  }
}
