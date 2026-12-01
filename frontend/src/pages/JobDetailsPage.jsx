import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  Ban,
  CalendarClock,
  FileSpreadsheet,
  Pause,
  Play,
  RotateCcw,
  RotateCw,
} from 'lucide-react';
import {
  cancelExecution,
  getJob,
  getJobExecutions,
  pauseJob,
  resumeJob,
  retryExecution,
  runJobNow,
} from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { usePolling } from '../hooks/usePolling';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { ErrorAlert, SuccessAlert } from '../components/ErrorAlert';
import { DataTable } from '../components/DataTable';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { ScheduleModal } from '../components/ScheduleModal';
import { CsvPreviewModal } from '../components/CsvPreviewModal';
import { ExecutionStatusBadge, JobTypeBadge, ScheduleBadge } from '../components/StatusBadge';
import { DEMO_FAILURE_LABELS, describeSchedule, formatDateTime, formatRelativeTime } from '../utils/formatters';

export function JobDetailsPage() {
  const { id } = useParams();
  const navigate = useNavigate();

  const [job, setJob] = useState(null);
  const [executions, setExecutions] = useState({ items: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busyAction, setBusyAction] = useState(false);

  const [editingSchedule, setEditingSchedule] = useState(false);
  const [previewArtifactId, setPreviewArtifactId] = useState(null);
  const [confirmState, setConfirmState] = useState(null);

  const loadData = useCallback(async () => {
    try {
      const [jobData, execData] = await Promise.all([
        getJob(id),
        getJobExecutions(id, { status: statusFilter, page, size: 10 }),
      ]);
      setJob(jobData);
      setExecutions(execData);
      setError('');
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load job details.'));
    } finally {
      setLoading(false);
    }
  }, [id, statusFilter, page]);

  useEffect(() => {
    setLoading(true);
    loadData();
  }, [loadData]);

  usePolling(loadData, 3500, true);

  const handleRunNow = async () => {
    setBusyAction(true);
    setError('');
    setNotice('');
    try {
      const createdExec = await runJobNow(job.id);
      setNotice(`Queued manual execution #${createdExec.id} (status: ${createdExec.status}).`);
      await loadData();
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to trigger execution.'));
    } finally {
      setBusyAction(false);
    }
  };

  const handlePauseResume = async () => {
    setBusyAction(true);
    setError('');
    setNotice('');
    try {
      if (job.paused) {
        await resumeJob(job.id);
        setNotice(`Resumed recurring job "${job.name}".`);
      } else {
        await pauseJob(job.id);
        setNotice(`Paused recurring job "${job.name}".`);
      }
      await loadData();
    } catch (err) {
      setError(extractErrorMessage(err, 'Unable to update pause state.'));
    } finally {
      setBusyAction(false);
    }
  };

  const executeConfirmedAction = async () => {
    if (!confirmState) return;
    setBusyAction(true);
    setError('');
    setNotice('');
    try {
      if (confirmState.type === 'cancel') {
        const updated = await cancelExecution(confirmState.executionId);
        setNotice(`Execution #${updated.id} cancelled.`);
      } else if (confirmState.type === 'retry') {
        const updated = await retryExecution(confirmState.executionId);
        setNotice(`Execution #${updated.id} manually queued for retry.`);
      }
      setConfirmState(null);
      await loadData();
    } catch (err) {
      setError(extractErrorMessage(err, 'Action failed.'));
      setConfirmState(null);
    } finally {
      setBusyAction(false);
    }
  };

  if (loading && !job) {
    return <LoadingSpinner label="Loading job configuration..." />;
  }

  const isRecurring = job && (job.scheduleType === 'INTERVAL' || job.scheduleType === 'DAILY');

  const execColumns = [
    {
      key: 'id',
      header: 'Exec ID',
      render: (row) => <span className="font-mono text-xs font-semibold text-slate-800">#{row.id}</span>,
    },
    {
      key: 'status',
      header: 'Status',
      render: (row) => <ExecutionStatusBadge status={row.status} />,
    },
    {
      key: 'triggerType',
      header: 'Trigger',
      render: (row) => <span className="text-xs font-medium text-slate-600">{row.triggerType}</span>,
    },
    {
      key: 'attempts',
      header: 'Attempts',
      render: (row) => (
        <span className="text-xs font-medium text-slate-700">
          {row.attemptCount} / {row.maxTotalAttempts}
        </span>
      ),
    },
    {
      key: 'worker',
      header: 'Worker',
      render: (row) =>
        row.claimedByWorkerId ? (
          <span className="inline-block whitespace-nowrap rounded bg-slate-100 px-2 py-0.5 font-mono text-xs text-slate-700">
            {row.claimedByWorkerId}
          </span>
        ) : (
          <span className="text-xs text-slate-400">—</span>
        ),
    },
    {
      key: 'scheduledFor',
      header: 'Scheduled / Created',
      render: (row) => (
        <div className="text-xs">
          <p className="text-slate-700">{formatDateTime(row.scheduledFor)}</p>
          <p className="text-[11px] text-slate-400">{formatRelativeTime(row.createdAt)}</p>
        </div>
      ),
    },
    {
      key: 'summary',
      header: 'Result / Error',
      render: (row) => (
        <p className="max-w-xs truncate text-xs text-slate-600" title={row.lastError || row.resultSummary || ''}>
          {row.lastError ? (
            <span className="text-rose-700">{row.lastError}</span>
          ) : (
            row.resultSummary || '—'
          )}
        </p>
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      render: (row) => {
        const canCancel = ['SCHEDULED', 'PENDING', 'RETRY_WAIT'].includes(row.status);
        const canRetry = row.status === 'DEAD_LETTER';
        return (
          <div className="flex flex-wrap items-center gap-1.5" onClick={(e) => e.stopPropagation()}>
            <Link
              to={`/executions/${row.id}`}
              className="rounded-md border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              Timeline
            </Link>
            {row.artifacts?.length > 0 && (
              <button
                type="button"
                onClick={() => setPreviewArtifactId(row.artifacts[0].id)}
                className="inline-flex items-center gap-1 rounded-md border border-violet-200 bg-violet-50 px-2.5 py-1 text-xs font-medium text-violet-700 hover:bg-violet-100"
              >
                <FileSpreadsheet className="h-3.5 w-3.5" />
                CSV
              </button>
            )}
            {canCancel && (
              <button
                type="button"
                disabled={busyAction}
                onClick={() =>
                  setConfirmState({
                    type: 'cancel',
                    executionId: row.id,
                    title: `Cancel Execution #${row.id}?`,
                    message: 'Pending or waiting execution will transition to CANCELLED and will not run.',
                    variant: 'danger',
                  })
                }
                className="inline-flex items-center gap-1 rounded-md border border-rose-200 bg-rose-50 px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-100"
              >
                <Ban className="h-3.5 w-3.5" />
                Cancel
              </button>
            )}
            {canRetry && (
              <button
                type="button"
                disabled={busyAction}
                onClick={() =>
                  setConfirmState({
                    type: 'retry',
                    executionId: row.id,
                    title: `Manually Retry Execution #${row.id}?`,
                    message: 'Prior failed attempts are preserved and a fresh retry cycle will be queued.',
                    variant: 'primary',
                  })
                }
                className="inline-flex items-center gap-1 rounded-md border border-blue-200 bg-blue-50 px-2.5 py-1 text-xs font-medium text-blue-700 hover:bg-blue-100"
              >
                <RotateCw className="h-3.5 w-3.5" />
                Retry
              </button>
            )}
          </div>
        );
      },
    },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link
            to="/jobs"
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-300 bg-white text-slate-600 hover:bg-slate-50"
            aria-label="Back to jobs"
          >
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h2 className="text-xl font-bold text-slate-900">{job?.name || `Job #${id}`}</h2>
              {job && <JobTypeBadge jobType={job.jobType} />}
            </div>
            <p className="text-xs text-slate-500">
              Job ID #{job?.id} • Created {formatDateTime(job?.createdAt)}
            </p>
          </div>
        </div>

        {job && (
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              disabled={busyAction}
              onClick={handleRunNow}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white shadow-sm hover:bg-blue-700 disabled:opacity-50"
            >
              <Play className="h-3.5 w-3.5" />
              Run Now
            </button>
            <button
              type="button"
              disabled={busyAction}
              onClick={() => setEditingSchedule(true)}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              <CalendarClock className="h-3.5 w-3.5" />
              Edit Schedule
            </button>
            {isRecurring && (
              <button
                type="button"
                disabled={busyAction}
                onClick={handlePauseResume}
                className={`inline-flex items-center gap-1.5 rounded-lg border px-3.5 py-2 text-xs font-semibold disabled:opacity-50 ${
                  job.paused
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                    : 'border-amber-200 bg-amber-50 text-amber-800 hover:bg-amber-100'
                }`}
              >
                {job.paused ? <RotateCcw className="h-3.5 w-3.5" /> : <Pause className="h-3.5 w-3.5" />}
                {job.paused ? 'Resume Schedule' : 'Pause Schedule'}
              </button>
            )}
          </div>
        )}
      </div>

      <ErrorAlert message={error} onDismiss={() => setError('')} />
      <SuccessAlert message={notice} onDismiss={() => setNotice('')} />

      {job && (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          {/* Job Payload Config */}
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">Job Configuration</h3>
            <dl className="mt-3 space-y-2 text-xs">
              {Object.entries(job.payload || {}).map(([key, val]) => (
                <div key={key} className="flex flex-col border-b border-slate-100 pb-2 last:border-0">
                  <dt className="font-semibold text-slate-500">{key}</dt>
                  <dd className="mt-0.5 break-all font-mono text-slate-800">{String(val)}</dd>
                </div>
              ))}
              {job.demoFailureMode && job.demoFailureMode !== 'NONE' && (
                <div className="pt-1">
                  <dt className="font-semibold text-amber-700">Demo Failure Mode</dt>
                  <dd className="mt-0.5 font-medium text-amber-800">
                    {DEMO_FAILURE_LABELS[job.demoFailureMode] || job.demoFailureMode}
                  </dd>
                </div>
              )}
            </dl>
          </div>

          {/* Schedule Config */}
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              Scheduling Configuration
            </h3>
            <div className="mt-3 space-y-2.5 text-xs">
              <div>
                <ScheduleBadge scheduleType={job.scheduleType} paused={job.paused} />
              </div>
              <p className="text-slate-700">
                <strong>Policy:</strong> {describeSchedule(job)}
              </p>
              <p className="text-slate-700">
                <strong>Next Run:</strong> {job.nextRunAt ? formatDateTime(job.nextRunAt) : 'Not recurring'}
              </p>
              <p className="text-slate-500">
                <strong>Last Updated:</strong> {formatDateTime(job.updatedAt)}
              </p>
            </div>
          </div>

          {/* Retry Config */}
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">Retry Configuration</h3>
            <div className="mt-3 space-y-2 text-xs text-slate-700">
              <p>
                <strong>Max Retries:</strong> {job.maxRetries}
              </p>
              <p>
                <strong>Total Attempts Allowed:</strong> {1 + job.maxRetries} (1 initial + {job.maxRetries} retry)
              </p>
              <p>
                <strong>Retry Delay:</strong> {job.retryDelaySeconds} second(s)
              </p>
            </div>
          </div>
        </div>
      )}

      {/* Executions List */}
      <div className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="text-base font-semibold text-slate-900">Execution History</h3>
            <p className="text-xs text-slate-500">
              Click any execution row to inspect full attempt logs, worker claims, and CSV outputs.
            </p>
          </div>
          <select
            aria-label="Filter executions by status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 focus:border-blue-600 focus:outline-none"
          >
            <option value="">All Statuses</option>
            <option value="SCHEDULED">Scheduled</option>
            <option value="PENDING">Pending</option>
            <option value="RUNNING">Running</option>
            <option value="RETRY_WAIT">Retry Wait</option>
            <option value="SUCCESS">Success</option>
            <option value="DEAD_LETTER">Dead Letter</option>
            <option value="CANCELLED">Cancelled</option>
          </select>
        </div>

        <DataTable
          columns={execColumns}
          rows={executions.items}
          loading={loading}
          pagination={executions}
          onPageChange={(next) => setPage(next)}
          emptyTitle="No executions recorded yet"
          emptyDescription="Scheduled executions or manual runs will appear here."
          onRowClick={(row) => navigate(`/executions/${row.id}`)}
        />
      </div>

      {editingSchedule && job && (
        <ScheduleModal
          job={job}
          onClose={() => setEditingSchedule(false)}
          onSaved={(updated) => {
            setEditingSchedule(false);
            setJob(updated);
            setNotice(`Schedule updated for "${updated.name}".`);
            loadData();
          }}
        />
      )}

      {previewArtifactId && (
        <CsvPreviewModal artifactId={previewArtifactId} onClose={() => setPreviewArtifactId(null)} />
      )}

      <ConfirmDialog
        open={Boolean(confirmState)}
        title={confirmState?.title || ''}
        message={confirmState?.message || ''}
        variant={confirmState?.variant || 'primary'}
        confirmLabel={confirmState?.type === 'cancel' ? 'Cancel Execution' : 'Retry Execution'}
        loading={busyAction}
        onConfirm={executeConfirmedAction}
        onCancel={() => setConfirmState(null)}
      />
    </div>
  );
}
