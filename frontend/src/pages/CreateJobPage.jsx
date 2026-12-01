import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  FileSpreadsheet,
  Globe,
  Mail,
  PlusCircle,
  RotateCw,
  ShieldCheck,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { createJob, getEmailPolicy } from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { ErrorAlert, SuccessAlert } from '../components/ErrorAlert';
import { defaultFutureLocalInput, localInputToUtcIso } from '../utils/formatters';

const EMAIL_FORMAT_REGEX = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

function validateRecipientAgainstPolicy(rawEmail, policy) {
  const normalized = (rawEmail || '').trim().toLowerCase();
  if (!normalized) {
    return 'Recipient email is required.';
  }
  if (!EMAIL_FORMAT_REGEX.test(normalized)) {
    return 'Please enter a valid email address.';
  }
  if (!policy) {
    return '';
  }
  const addresses = policy.allowedAddresses || [];
  const domains = policy.allowedDomains || [];
  if (addresses.length === 0 && domains.length === 0) {
    return 'No permitted recipients or domains are configured in JOBFLOW_EMAIL_ALLOWLIST.';
  }
  const isAllowedAddress = addresses.includes(normalized);
  const isAllowedDomain = domains.some((domain) => normalized.endsWith(domain));
  if (!isAllowedAddress && !isAllowedDomain) {
    const allowedSummary = [...addresses, ...domains].join(', ');
    return `Recipient '${normalized}' is not permitted by the server allowlist (${allowedSummary}).`;
  }
  return '';
}

const JOB_TYPES = [
  {
    value: 'GENERATE_REPORT',
    label: 'Generate CSV Report',
    description: 'Query shipments in PostgreSQL and produce a downloadable CSV artifact.',
    icon: FileSpreadsheet,
  },
  {
    value: 'HEALTH_CHECK',
    label: 'Website Health Check',
    description: 'Run an SSRF-safe HTTP GET check against an allowlisted public URL.',
    icon: Globe,
  },
  {
    value: 'SEND_EMAIL',
    label: 'Send Email',
    description: 'Send a notification via JavaMailSender to an allowlisted recipient.',
    icon: Mail,
  },
];

const SCHEDULE_TYPES = [
  { value: 'IMMEDIATE', label: 'Run immediately' },
  { value: 'ONCE', label: 'Run once (future date/time)' },
  { value: 'INTERVAL', label: 'Recurring interval' },
  { value: 'DAILY', label: 'Daily execution (UTC)' },
];

const REPORT_TYPES = [
  { value: 'ALL_SHIPMENTS', label: 'All Shipments (detailed rows + summary)' },
  { value: 'STATUS_SUMMARY', label: 'Status Summary (grouped counts + totals)' },
  { value: 'DELAYED_AND_EXCEPTIONS', label: 'Delayed & Exception Shipments Only' },
];

export function CreateJobPage() {
  const { user } = useAuth();
  const demoEnabled = Boolean(user?.demoModeEnabled);

  const [name, setName] = useState('');
  const [jobType, setJobType] = useState('GENERATE_REPORT');

  // SEND_EMAIL fields & backend allowlist policy
  const [emailPolicy, setEmailPolicy] = useState(null);
  const [emailPolicyError, setEmailPolicyError] = useState('');
  const [recipientMode, setRecipientMode] = useState('select');
  const [selectedAddress, setSelectedAddress] = useState('');
  const [customRecipient, setCustomRecipient] = useState('');
  const [subject, setSubject] = useState('');
  const [message, setMessage] = useState('');

  useEffect(() => {
    let active = true;
    getEmailPolicy()
      .then((policy) => {
        if (!active) return;
        setEmailPolicy(policy);
        const addresses = policy?.allowedAddresses || [];
        if (addresses.length > 0) {
          setRecipientMode('select');
          setSelectedAddress(addresses[0]);
        } else {
          setRecipientMode('custom');
        }
      })
      .catch((err) => {
        if (active) {
          setEmailPolicyError(extractErrorMessage(err, 'Unable to load permitted email recipients.'));
        }
      });
    return () => {
      active = false;
    };
  }, []);

  const allowedAddresses = emailPolicy?.allowedAddresses || [];
  const allowedDomains = emailPolicy?.allowedDomains || [];
  const effectiveRecipient =
    recipientMode === 'select' && allowedAddresses.length > 0 ? selectedAddress : customRecipient;

  const recipientValidationError = useMemo(() => {
    if (jobType !== 'SEND_EMAIL') return '';
    if (recipientMode === 'custom' && !customRecipient.trim()) return '';
    return validateRecipientAgainstPolicy(effectiveRecipient, emailPolicy);
  }, [jobType, recipientMode, customRecipient, effectiveRecipient, emailPolicy]);

  // GENERATE_REPORT fields
  const [reportType, setReportType] = useState('ALL_SHIPMENTS');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');

  // HEALTH_CHECK fields
  const [targetUrl, setTargetUrl] = useState('https://example.com');

  // Schedule fields
  const [scheduleType, setScheduleType] = useState('IMMEDIATE');
  const [scheduledAtLocal, setScheduledAtLocal] = useState(() => defaultFutureLocalInput(5));
  const [intervalSeconds, setIntervalSeconds] = useState(30);
  const [dailyTime, setDailyTime] = useState('09:00');

  // Retry fields
  const [maxRetries, setMaxRetries] = useState(2);
  const [retryDelaySeconds, setRetryDelaySeconds] = useState(5);

  // Demo failure mode
  const [demoFailureMode, setDemoFailureMode] = useState('NONE');

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [createdJob, setCreatedJob] = useState(null);

  const buildPayload = () => {
    if (jobType === 'SEND_EMAIL') {
      return {
        recipientEmail: effectiveRecipient.trim(),
        subject: subject.trim(),
        message: message.trim(),
      };
    }
    if (jobType === 'GENERATE_REPORT') {
      const payload = { reportType };
      if (startDate) payload.startDate = startDate;
      if (endDate) payload.endDate = endDate;
      return payload;
    }
    return {
      targetUrl: targetUrl.trim(),
    };
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setCreatedJob(null);

    if (!name.trim()) {
      setError('Job name is required.');
      return;
    }

    if (jobType === 'SEND_EMAIL') {
      const emailErr = validateRecipientAgainstPolicy(effectiveRecipient, emailPolicy);
      if (emailErr) {
        setError(emailErr);
        return;
      }
    }

    let scheduledAtUtc = null;
    if (scheduleType === 'ONCE') {
      scheduledAtUtc = localInputToUtcIso(scheduledAtLocal);
      if (!scheduledAtUtc) {
        setError('Please select a valid future date and time.');
        return;
      }
    }

    const requestBody = {
      name: name.trim(),
      jobType,
      payload: buildPayload(),
      scheduleType,
      scheduledAt: scheduleType === 'ONCE' ? scheduledAtUtc : null,
      intervalSeconds: scheduleType === 'INTERVAL' ? Number(intervalSeconds) : null,
      dailyTime: scheduleType === 'DAILY' ? dailyTime : null,
      maxRetries: Number(maxRetries),
      retryDelaySeconds: Number(retryDelaySeconds),
      demoFailureMode: demoEnabled ? demoFailureMode : 'NONE',
    };

    setSubmitting(true);
    try {
      const result = await createJob(requestBody);
      setCreatedJob(result);
      setName('');
      if (jobType === 'SEND_EMAIL') {
        setSubject('');
        setMessage('');
      }
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to create job.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <h2 className="text-xl font-bold text-slate-900">Create New Job</h2>
        <p className="text-sm text-slate-500">
          Configure job payload, scheduling policy, and automatic retry behavior.
        </p>
      </div>

      <ErrorAlert message={error} onDismiss={() => setError('')} />

      {createdJob && (
        <SuccessAlert
          message={
            <div className="flex flex-wrap items-center justify-between gap-3">
              <span>
                Job <strong>{createdJob.name}</strong> (#{createdJob.id}) created successfully!
                {createdJob.latestExecutionId
                  ? ` Initial execution #${createdJob.latestExecutionId} is ${createdJob.latestStatus}.`
                  : ''}
              </span>
              <div className="flex items-center gap-2">
                <Link
                  to={`/jobs/${createdJob.id}`}
                  className="rounded-md bg-emerald-700 px-3 py-1 text-xs font-semibold text-white hover:bg-emerald-800"
                >
                  View Job Details
                </Link>
                {createdJob.latestExecutionId && (
                  <Link
                    to={`/executions/${createdJob.latestExecutionId}`}
                    className="rounded-md border border-emerald-700 bg-white px-3 py-1 text-xs font-semibold text-emerald-800 hover:bg-emerald-100"
                  >
                    Track Execution #{createdJob.latestExecutionId}
                  </Link>
                )}
              </div>
            </div>
          }
          onDismiss={() => setCreatedJob(null)}
        />
      )}

      <form onSubmit={handleSubmit} className="space-y-6">
        {/* Card 1: Job Type & Basic Info */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="text-base font-semibold text-slate-900">1. Job Type &amp; Identification</h3>
          <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-3">
            {JOB_TYPES.map((typeOption) => {
              const Icon = typeOption.icon;
              const selected = jobType === typeOption.value;
              return (
                <button
                  key={typeOption.value}
                  type="button"
                  onClick={() => setJobType(typeOption.value)}
                  className={`flex flex-col items-start rounded-xl border p-4 text-left transition-all ${
                    selected
                      ? 'border-blue-600 bg-blue-50/70 ring-2 ring-blue-600/20'
                      : 'border-slate-200 bg-white hover:border-slate-300 hover:bg-slate-50'
                  }`}
                >
                  <Icon className={`h-5 w-5 ${selected ? 'text-blue-600' : 'text-slate-500'}`} />
                  <span className="mt-2.5 text-sm font-semibold text-slate-900">{typeOption.label}</span>
                  <span className="mt-1 text-xs leading-relaxed text-slate-500">{typeOption.description}</span>
                </button>
              );
            })}
          </div>

          <div className="mt-5">
            <label htmlFor="jobName" className="block text-xs font-semibold uppercase tracking-wide text-slate-700">
              Job Name *
            </label>
            <input
              id="jobName"
              type="text"
              maxLength={200}
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g., Daily Shipment Audit CSV"
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm text-slate-900 focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
            />
          </div>
        </div>

        {/* Card 2: Type-specific Payload */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="text-base font-semibold text-slate-900">2. Job Payload Configuration</h3>

          {jobType === 'SEND_EMAIL' && (
            <div className="mt-4 space-y-4">
              {emailPolicyError ? (
                <ErrorAlert message={emailPolicyError} onDismiss={() => setEmailPolicyError('')} />
              ) : (
                <div className="rounded-lg border border-blue-200 bg-blue-50/70 px-4 py-3 text-xs text-slate-700">
                  <div className="flex items-center gap-1.5 font-semibold text-slate-900">
                    <ShieldCheck className="h-4 w-4 text-blue-600" />
                    <span>Configured Email Allowlist &amp; Rate Limit</span>
                  </div>
                  {!emailPolicy ? (
                    <p className="mt-1 text-slate-500">Loading permitted recipients from server...</p>
                  ) : allowedAddresses.length === 0 && allowedDomains.length === 0 ? (
                    <p className="mt-1 font-medium text-rose-700">
                      No permitted recipients or domains are currently configured in{' '}
                      <code>JOBFLOW_EMAIL_ALLOWLIST</code>.
                    </p>
                  ) : (
                    <div className="mt-2 space-y-1.5">
                      {allowedAddresses.length > 0 && (
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="font-medium text-slate-600">Permitted emails:</span>
                          {allowedAddresses.map((addr) => (
                            <span
                              key={addr}
                              className="rounded-md border border-blue-200 bg-white px-2 py-0.5 font-mono text-[11px] text-blue-800"
                            >
                              {addr}
                            </span>
                          ))}
                        </div>
                      )}
                      {allowedDomains.length > 0 && (
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="font-medium text-slate-600">Permitted domains:</span>
                          {allowedDomains.map((dom) => (
                            <span
                              key={dom}
                              className="rounded-md border border-indigo-200 bg-white px-2 py-0.5 font-mono text-[11px] text-indigo-800"
                            >
                              {dom}
                            </span>
                          ))}
                        </div>
                      )}
                      <p className="text-[11px] text-slate-500">
                        Hourly rate limit: up to <strong>{emailPolicy.maxPerHour}</strong> emails/hour.
                      </p>
                    </div>
                  )}
                </div>
              )}

              <div>
                <label
                  htmlFor={allowedAddresses.length > 0 ? 'recipientSelect' : 'recipientEmail'}
                  className="block text-xs font-semibold uppercase text-slate-700"
                >
                  Recipient Email *
                </label>

                {allowedAddresses.length > 0 && (
                  <select
                    id="recipientSelect"
                    value={recipientMode === 'select' ? selectedAddress : '__CUSTOM__'}
                    onChange={(e) => {
                      const val = e.target.value;
                      if (val === '__CUSTOM__') {
                        setRecipientMode('custom');
                      } else {
                        setRecipientMode('select');
                        setSelectedAddress(val);
                      }
                    }}
                    className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
                  >
                    {allowedAddresses.map((addr) => (
                      <option key={addr} value={addr}>
                        {addr}
                      </option>
                    ))}
                    <option value="__CUSTOM__">
                      {allowedDomains.length > 0
                        ? `Enter custom email (${allowedDomains.join(', ')})...`
                        : 'Enter another email address manually...'}
                    </option>
                  </select>
                )}

                {(recipientMode === 'custom' || allowedAddresses.length === 0) && (
                  <input
                    id="recipientEmail"
                    type="email"
                    required
                    value={customRecipient}
                    onChange={(e) => setCustomRecipient(e.target.value)}
                    placeholder={
                      allowedDomains.length > 0
                        ? `user${allowedDomains[0]}`
                        : 'Enter permitted recipient email address'
                    }
                    className={`mt-2 block w-full rounded-lg border px-3.5 py-2.5 text-sm focus:outline-none focus:ring-2 ${
                      recipientValidationError
                        ? 'border-rose-400 bg-rose-50/40 text-rose-900 focus:border-rose-500 focus:ring-rose-500/20'
                        : 'border-slate-300 text-slate-900 focus:border-blue-600 focus:ring-blue-600/20'
                    }`}
                  />
                )}

                {recipientValidationError && (
                  <p role="alert" className="mt-1.5 text-xs font-medium text-rose-700">
                    {recipientValidationError}
                  </p>
                )}
              </div>
              <div>
                <label htmlFor="emailSubject" className="block text-xs font-semibold uppercase text-slate-700">
                  Email Subject *
                </label>
                <input
                  id="emailSubject"
                  type="text"
                  maxLength={200}
                  required
                  value={subject}
                  onChange={(e) => setSubject(e.target.value)}
                  placeholder="Shipment Summary Notification"
                  className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
                />
              </div>
              <div>
                <label htmlFor="emailMessage" className="block text-xs font-semibold uppercase text-slate-700">
                  Message Body *
                </label>
                <textarea
                  id="emailMessage"
                  rows={4}
                  maxLength={5000}
                  required
                  value={message}
                  onChange={(e) => setMessage(e.target.value)}
                  placeholder="Enter message content..."
                  className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
                />
              </div>
            </div>
          )}

          {jobType === 'GENERATE_REPORT' && (
            <div className="mt-4 space-y-4">
              <div>
                <label htmlFor="reportType" className="block text-xs font-semibold uppercase text-slate-700">
                  Report Type
                </label>
                <select
                  id="reportType"
                  value={reportType}
                  onChange={(e) => setReportType(e.target.value)}
                  className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
                >
                  {REPORT_TYPES.map((rt) => (
                    <option key={rt.value} value={rt.value}>
                      {rt.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="startDate" className="block text-xs font-semibold uppercase text-slate-700">
                    Start Date (Optional)
                  </label>
                  <input
                    id="startDate"
                    type="date"
                    value={startDate}
                    onChange={(e) => setStartDate(e.target.value)}
                    className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
                  />
                </div>
                <div>
                  <label htmlFor="endDate" className="block text-xs font-semibold uppercase text-slate-700">
                    End Date (Optional)
                  </label>
                  <input
                    id="endDate"
                    type="date"
                    value={endDate}
                    onChange={(e) => setEndDate(e.target.value)}
                    className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
                  />
                </div>
              </div>
            </div>
          )}

          {jobType === 'HEALTH_CHECK' && (
            <div className="mt-4 space-y-3">
              <div>
                <label htmlFor="targetUrl" className="block text-xs font-semibold uppercase text-slate-700">
                  Approved Website URL *
                </label>
                <input
                  id="targetUrl"
                  type="url"
                  required
                  value={targetUrl}
                  onChange={(e) => setTargetUrl(e.target.value)}
                  placeholder="https://example.com"
                  className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
                />
                <p className="mt-1.5 text-xs text-slate-500">
                  Must use <code>http://</code> or <code>https://</code> on an allowlisted public host (e.g.,{' '}
                  <code>example.com</code>, <code>httpbin.org</code>, <code>api.github.com</code>,{' '}
                  <code>www.google.com</code>). Localhost and private IPs are blocked for SSRF protection.
                </p>
              </div>
            </div>
          )}
        </div>

        {/* Card 3: Scheduling */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2">
            <CalendarClock className="h-5 w-5 text-blue-600" />
            <h3 className="text-base font-semibold text-slate-900">3. Scheduling Options</h3>
          </div>

          <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
            {SCHEDULE_TYPES.map((option) => (
              <label
                key={option.value}
                className={`flex cursor-pointer items-center gap-2.5 rounded-lg border p-3 text-sm font-medium transition-colors ${
                  scheduleType === option.value
                    ? 'border-blue-600 bg-blue-50 text-blue-900'
                    : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                }`}
              >
                <input
                  type="radio"
                  name="scheduleType"
                  value={option.value}
                  checked={scheduleType === option.value}
                  onChange={(e) => setScheduleType(e.target.value)}
                  className="text-blue-600 focus:ring-blue-600"
                />
                <span>{option.label}</span>
              </label>
            ))}
          </div>

          {scheduleType === 'ONCE' && (
            <div className="mt-4">
              <label htmlFor="scheduledAtLocal" className="block text-xs font-semibold uppercase text-slate-700">
                Run Date &amp; Time (Your Local Time → Converted to UTC) *
              </label>
              <input
                id="scheduledAtLocal"
                type="datetime-local"
                required
                value={scheduledAtLocal}
                onChange={(e) => setScheduledAtLocal(e.target.value)}
                className="mt-1.5 block w-full max-w-sm rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
              {scheduledAtLocal && (
                <p className="mt-1 text-xs text-slate-500">
                  UTC timestamp submitted: <code>{localInputToUtcIso(scheduledAtLocal)}</code>
                </p>
              )}
            </div>
          )}

          {scheduleType === 'INTERVAL' && (
            <div className="mt-4">
              <label htmlFor="intervalSeconds" className="block text-xs font-semibold uppercase text-slate-700">
                Interval (Seconds, 5 to 86400) *
              </label>
              <input
                id="intervalSeconds"
                type="number"
                min={5}
                max={86400}
                required
                value={intervalSeconds}
                onChange={(e) => setIntervalSeconds(e.target.value)}
                className="mt-1.5 block w-full max-w-xs rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
          )}

          {scheduleType === 'DAILY' && (
            <div className="mt-4">
              <label htmlFor="dailyTime" className="block text-xs font-semibold uppercase text-slate-700">
                Daily Execution Time (24-hour HH:mm in UTC) *
              </label>
              <input
                id="dailyTime"
                type="time"
                required
                value={dailyTime}
                onChange={(e) => setDailyTime(e.target.value)}
                className="mt-1.5 block w-full max-w-xs rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
          )}
        </div>

        {/* Card 4: Retry Policy */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2">
            <RotateCw className="h-5 w-5 text-blue-600" />
            <h3 className="text-base font-semibold text-slate-900">4. Retry Configuration</h3>
          </div>

          <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="maxRetries" className="block text-xs font-semibold uppercase text-slate-700">
                Maximum Retries (0 to 20)
              </label>
              <input
                id="maxRetries"
                type="number"
                min={0}
                max={20}
                value={maxRetries}
                onChange={(e) => setMaxRetries(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
            <div>
              <label htmlFor="retryDelaySeconds" className="block text-xs font-semibold uppercase text-slate-700">
                Retry Delay (Seconds, 1 to 86400)
              </label>
              <input
                id="retryDelaySeconds"
                type="number"
                min={1}
                max={86400}
                value={retryDelaySeconds}
                onChange={(e) => setRetryDelaySeconds(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
          </div>

          <div className="mt-3 flex items-center gap-2 rounded-lg bg-slate-50 px-3.5 py-2.5 text-xs text-slate-700">
            <CheckCircle2 className="h-4 w-4 text-blue-600" />
            <span>
              Maximum total attempts: <strong>1 initial attempt + {Number(maxRetries) || 0} retry(s)</strong> ={' '}
              <strong>{1 + (Number(maxRetries) || 0)} total attempts</strong> before moving to Dead Letter.
            </span>
          </div>
        </div>

        {/* Card 5: Demonstration Options (only shown if backend demoModeEnabled is true) */}
        {demoEnabled && (
          <div className="rounded-xl border border-amber-200 bg-amber-50/50 p-6 shadow-sm">
            <div className="flex items-center gap-2">
              <AlertTriangle className="h-5 w-5 text-amber-600" />
              <h3 className="text-base font-semibold text-slate-900">5. Demonstration Failure Injection</h3>
            </div>
            <p className="mt-1 text-xs text-slate-600">
              Enabled because <code>demoModeEnabled=true</code> on the backend. Simulate transient or permanent
              worker failures to test automatic retries and dead-letter handling.
            </p>
            <select
              id="demoFailureMode"
              value={demoFailureMode}
              onChange={(e) => setDemoFailureMode(e.target.value)}
              className="mt-3 block w-full max-w-md rounded-lg border border-amber-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
            >
              <option value="NONE">Normal execution (no simulated failure)</option>
              <option value="FAIL_FIRST_1">Fail first attempt (auto-recovers on attempt 2)</option>
              <option value="FAIL_FIRST_2">Fail first two attempts (auto-recovers on attempt 3)</option>
              <option value="ALWAYS_FAIL">Always fail (exhausts retries → Dead Letter)</option>
            </select>
          </div>
        )}

        <div className="flex items-center justify-end gap-3">
          <Link
            to="/jobs"
            className="rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-semibold text-slate-700 hover:bg-slate-50"
          >
            Cancel
          </Link>
          <button
            type="submit"
            disabled={submitting}
            className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-5 py-2.5 text-sm font-semibold text-white shadow-sm hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
          >
            <PlusCircle className="h-4 w-4" />
            {submitting ? 'Creating Job...' : 'Create Job'}
          </button>
        </div>
      </form>
    </div>
  );
}
