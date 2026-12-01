import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AlertOctagon, History, RotateCw } from 'lucide-react';
import { listDeadLetterExecutions, retryExecution } from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { usePolling } from '../hooks/usePolling';
import { DataTable } from '../components/DataTable';
import { ErrorAlert, SuccessAlert } from '../components/ErrorAlert';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { ExecutionStatusBadge, JobTypeBadge } from '../components/StatusBadge';
import { formatDateTime, formatRelativeTime } from '../utils/formatters';

export function FailedJobsPage() {
  const navigate = useNavigate();

  const [data, setData] = useState({ items: [], page: 0, size: 15, totalElements: 0, totalPages: 0 });
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [retryingExec, setRetryingExec] = useState(null);
  const [busy, setBusy] = useState(false);

  const loadDeadLetter = useCallback(async () => {
    try {
      const response = await listDeadLetterExecutions({ page, size: 15 });
      setData(response);
      setError('');
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load permanently failed jobs.'));
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    setLoading(true);
    loadDeadLetter();
  }, [loadDeadLetter]);

  usePolling(loadDeadLetter, 4000, true);

  const handleManualRetry = async () => {
    if (!retryingExec) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const updated = await retryExecution(retryingExec.id);
      setNotice(
        `Execution #${updated.id} ("${retryingExec.jobName}") re-queued to PENDING for a new retry cycle.`
      );
      setRetryingExec(null);
      await loadDeadLetter();
    } catch (err) {
      setError(extractErrorMessage(err, 'Manual retry failed.'));
      setRetryingExec(null);
    } finally {
      setBusy(false);
    }
  };

  const columns = [
    {
      key: 'id',
      header: 'Exec ID',
      render: (row) => <span className="font-mono text-xs font-semibold text-slate-800">#{row.id}</span>,
    },
    {
      key: 'job',
      header: 'Job Details',
      render: (row) => (
        <div className="min-w-[170px]">
          <Link
            to={`/jobs/${row.jobId}`}
            onClick={(e) => e.stopPropagation()}
            className="font-semibold text-slate-900 hover:text-blue-600"
          >
            {row.jobName}
          </Link>
          <div className="mt-1">
            <JobTypeBadge jobType={row.jobType} />
          </div>
        </div>
      ),
    },
    {
      key: 'status',
      header: 'Status',
      render: (row) => <ExecutionStatusBadge status={row.status} />,
    },
    {
      key: 'lastError',
      header: 'Failure Reason',
      render: (row) => (
        <p className="max-w-md break-words text-xs text-rose-700" title={row.lastError || ''}>
          {row.lastError || 'Execution exhausted retries'}
        </p>
      ),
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
      key: 'finishedAt',
      header: 'Last Failed',
      render: (row) => (
        <div className="whitespace-nowrap text-xs">
          <p className="font-medium text-slate-700">{formatRelativeTime(row.finishedAt)}</p>
          <p className="text-[11px] text-slate-400">{formatDateTime(row.finishedAt)}</p>
        </div>
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      render: (row) => (
        <div className="flex flex-wrap items-center gap-2" onClick={(e) => e.stopPropagation()}>
          <button
            type="button"
            onClick={() => setRetryingExec(row)}
            className="inline-flex items-center gap-1 whitespace-nowrap rounded-md bg-blue-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-blue-700"
          >
            <RotateCw className="h-3.5 w-3.5" />
            Manual Retry
          </button>
          <Link
            to={`/executions/${row.id}`}
            className="inline-flex items-center gap-1 whitespace-nowrap rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            <History className="h-3.5 w-3.5" />
            History
          </Link>
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-5">
      <div>
        <h2 className="text-xl font-bold text-slate-900">Failed Jobs (Dead-Letter Queue)</h2>
        <p className="text-sm text-slate-500">
          Executions that exhausted automatic retries or encountered non-retryable errors.
        </p>
      </div>

      <ErrorAlert message={error} onDismiss={() => setError('')} />
      <SuccessAlert message={notice} onDismiss={() => setNotice('')} />

      <DataTable
        columns={columns}
        rows={data.items}
        loading={loading}
        pagination={data}
        onPageChange={(next) => setPage(next)}
        emptyTitle="No permanently failed jobs"
        emptyDescription="Any execution that exhausts retries or hits a non-retryable error will appear here."
        emptyAction={
          <Link
            to="/dashboard"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
          >
            <AlertOctagon className="h-4 w-4 text-slate-400" />
            Return to Dashboard
          </Link>
        }
        onRowClick={(row) => navigate(`/executions/${row.id}`)}
      />

      <ConfirmDialog
        open={Boolean(retryingExec)}
        title={`Manually Retry Execution #${retryingExec?.id}?`}
        message={`This will re-queue "${retryingExec?.jobName}" to PENDING for a fresh retry cycle while keeping all prior attempt records.`}
        confirmLabel="Queue Manual Retry"
        loading={busy}
        onConfirm={handleManualRetry}
        onCancel={() => setRetryingExec(null)}
      />
    </div>
  );
}
