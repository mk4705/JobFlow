import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  Ban,
  CheckCircle2,
  Clock,
  Download,
  Eye,
  FileSpreadsheet,
  RotateCw,
  XCircle,
} from 'lucide-react';
import {
  cancelExecution,
  downloadArtifactCsv,
  getExecution,
  getExecutionAttempts,
  retryExecution,
} from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { usePolling } from '../hooks/usePolling';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { ErrorAlert, SuccessAlert } from '../components/ErrorAlert';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { CsvPreviewModal } from '../components/CsvPreviewModal';
import { ExecutionStatusBadge, JobTypeBadge } from '../components/StatusBadge';
import { formatBytes, formatDateTime, formatDuration, formatRelativeTime } from '../utils/formatters';

export function ExecutionDetailsPage() {
  const { id } = useParams();

  const [execution, setExecution] = useState(null);
  const [attempts, setAttempts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busyAction, setBusyAction] = useState(false);
  const [confirmAction, setConfirmAction] = useState(null);
  const [previewArtifactId, setPreviewArtifactId] = useState(null);

  const loadExecution = useCallback(async () => {
    try {
      const [execData, attemptsData] = await Promise.all([
        getExecution(id),
        getExecutionAttempts(id),
      ]);
      setExecution(execData);
      setAttempts(attemptsData);
      setError('');
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load execution timeline.'));
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    setLoading(true);
    loadExecution();
  }, [loadExecution]);

  const isTerminal = execution && ['SUCCESS', 'DEAD_LETTER', 'CANCELLED'].includes(execution.status);
  usePolling(loadExecution, 3000, !isTerminal);

  const handleConfirm = async () => {
    if (!confirmAction) return;
    setBusyAction(true);
    setError('');
    setNotice('');
    try {
      if (confirmAction === 'cancel') {
        const updated = await cancelExecution(id);
        setExecution(updated);
        setNotice(`Execution #${updated.id} was cancelled.`);
      } else if (confirmAction === 'retry') {
        const updated = await retryExecution(id);
        setExecution(updated);
        setNotice(`Execution #${updated.id} queued for manual retry.`);
      }
      setConfirmAction(null);
      await loadExecution();
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to update execution.'));
      setConfirmAction(null);
    } finally {
      setBusyAction(false);
    }
  };

  if (loading && !execution) {
    return <LoadingSpinner label="Loading execution timeline..." />;
  }

  const canCancel = execution && ['SCHEDULED', 'PENDING', 'RETRY_WAIT'].includes(execution.status);
  const canRetry = execution && execution.status === 'DEAD_LETTER';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link
            to={execution ? `/jobs/${execution.jobId}` : '/jobs'}
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-300 bg-white text-slate-600 hover:bg-slate-50"
            aria-label="Back to job"
          >
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h2 className="text-xl font-bold text-slate-900">Execution #{id}</h2>
              {execution && <ExecutionStatusBadge status={execution.status} />}
              {execution && <JobTypeBadge jobType={execution.jobType} />}
            </div>
            {execution && (
              <p className="mt-0.5 text-xs text-slate-500">
                Job:{' '}
                <Link to={`/jobs/${execution.jobId}`} className="font-semibold text-blue-600 hover:underline">
                  {execution.jobName} (#{execution.jobId})
                </Link>{' '}
                • Triggered via {execution.triggerType}
              </p>
            )}
          </div>
        </div>

        <div className="flex items-center gap-2">
          {canCancel && (
            <button
              type="button"
              disabled={busyAction}
              onClick={() => setConfirmAction('cancel')}
              className="inline-flex items-center gap-1.5 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2 text-xs font-semibold text-rose-700 hover:bg-rose-100 disabled:opacity-50"
            >
              <Ban className="h-3.5 w-3.5" />
              Cancel Execution
            </button>
          )}
          {canRetry && (
            <button
              type="button"
              disabled={busyAction}
              onClick={() => setConfirmAction('retry')}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white shadow-sm hover:bg-blue-700 disabled:opacity-50"
            >
              <RotateCw className="h-3.5 w-3.5" />
              Manual Retry
            </button>
          )}
        </div>
      </div>

      <ErrorAlert message={error} onDismiss={() => setError('')} />
      <SuccessAlert message={notice} onDismiss={() => setNotice('')} />

      {execution && (
        <>
          {/* Execution Summary Grid */}
          <div className="grid grid-cols-1 gap-4 rounded-xl border border-slate-200 bg-white p-5 shadow-sm sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <p className="text-[11px] font-semibold uppercase text-slate-500">Attempts Used</p>
              <p className="mt-1 text-sm font-semibold text-slate-900">
                {execution.attemptCount} of {execution.maxTotalAttempts} (delay {execution.retryDelaySeconds}s)
              </p>
            </div>
            <div>
              <p className="text-[11px] font-semibold uppercase text-slate-500">Claimed Worker</p>
              <p className="mt-1 font-mono text-sm font-semibold text-slate-900">
                {execution.claimedByWorkerId || 'Unassigned'}
              </p>
            </div>
            <div>
              <p className="text-[11px] font-semibold uppercase text-slate-500">Started / Finished</p>
              <p className="mt-1 text-xs text-slate-800">Start: {formatDateTime(execution.startedAt)}</p>
              <p className="text-xs text-slate-500">End: {formatDateTime(execution.finishedAt)}</p>
            </div>
            <div>
              <p className="text-[11px] font-semibold uppercase text-slate-500">Schedule &amp; Next Retry</p>
              <p className="mt-1 text-xs text-slate-800">For: {formatDateTime(execution.scheduledFor)}</p>
              <p className="text-xs text-slate-500">
                Retry: {execution.nextRetryAt ? `${formatRelativeTime(execution.nextRetryAt)} (${formatDateTime(execution.nextRetryAt)})` : '—'}
              </p>
            </div>

            {(execution.resultSummary || execution.lastError) && (
              <div className="border-t border-slate-100 pt-3 sm:col-span-2 lg:col-span-4">
                {execution.resultSummary && (
                  <p className="text-xs text-slate-700">
                    <strong className="text-slate-900">Result Summary:</strong> {execution.resultSummary}
                  </p>
                )}
                {execution.lastError && (
                  <p className="mt-1 text-xs text-rose-700">
                    <strong>Last Error:</strong> {execution.lastError}
                  </p>
                )}
              </div>
            )}
          </div>

          {/* CSV Report Artifacts */}
          {execution.artifacts && execution.artifacts.length > 0 && (
            <div className="rounded-xl border border-violet-200 bg-white p-5 shadow-sm">
              <div className="flex items-center gap-2">
                <FileSpreadsheet className="h-5 w-5 text-violet-600" />
                <h3 className="text-base font-semibold text-slate-900">Generated CSV Report Output</h3>
              </div>
              <div className="mt-4 space-y-3">
                {execution.artifacts.map((art) => (
                  <div
                    key={art.id}
                    className="flex flex-wrap items-center justify-between gap-4 rounded-lg border border-slate-200 bg-slate-50 p-4"
                  >
                    <div>
                      <p className="font-mono text-sm font-semibold text-slate-900">{art.fileName}</p>
                      <p className="mt-0.5 text-xs text-slate-500">
                        {formatBytes(art.fileSizeBytes)} • {art.contentType} • Created {formatDateTime(art.createdAt)}
                      </p>
                      {art.summary && (
                        <p className="mt-1 text-xs text-slate-700">
                          Type: <strong>{art.summary.reportType}</strong> • Shipments:{' '}
                          <strong>{art.summary.totalShipments}</strong> • Total Weight:{' '}
                          <strong>{art.summary.totalWeightKg} kg</strong>
                        </p>
                      )}
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => setPreviewArtifactId(art.id)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100"
                      >
                        <Eye className="h-3.5 w-3.5" />
                        Preview Table
                      </button>
                      <button
                        type="button"
                        onClick={() => downloadArtifactCsv(art.id, art.fileName)}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-2 text-xs font-semibold text-white hover:bg-blue-700"
                      >
                        <Download className="h-3.5 w-3.5" />
                        Download CSV
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Attempt Timeline */}
          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h3 className="text-base font-semibold text-slate-900">Attempt Timeline</h3>
            <p className="text-xs text-slate-500">
              Chronological audit trail of every worker attempt for this execution.
            </p>

            {attempts.length === 0 ? (
              <div className="mt-6 flex items-center gap-2 text-sm text-slate-500">
                <Clock className="h-4 w-4 text-slate-400" />
                <span>Waiting for a worker to claim and begin the first attempt...</span>
              </div>
            ) : (
              <ol className="mt-5 space-y-4">
                {attempts.map((attempt) => {
                  const isSuccess = attempt.success === true;
                  const isFailure = attempt.success === false;
                  return (
                    <li
                      key={attempt.id}
                      className={`rounded-xl border p-4 ${
                        isSuccess
                          ? 'border-emerald-200 bg-emerald-50/40'
                          : isFailure
                          ? 'border-rose-200 bg-rose-50/40'
                          : 'border-blue-200 bg-blue-50/40'
                      }`}
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex items-center gap-2.5">
                          {isSuccess ? (
                            <CheckCircle2 className="h-5 w-5 text-emerald-600" />
                          ) : isFailure ? (
                            <XCircle className="h-5 w-5 text-rose-600" />
                          ) : (
                            <Clock className="h-5 w-5 text-blue-600" />
                          )}
                          <span className="text-sm font-semibold text-slate-900">
                            Attempt #{attempt.attemptNumber}
                          </span>
                          <span className="rounded bg-white px-2 py-0.5 font-mono text-xs text-slate-700 ring-1 ring-slate-200">
                            {attempt.workerId}
                          </span>
                        </div>
                        <span className="text-xs font-medium text-slate-600">
                          Duration: {formatDuration(attempt.durationMs)}
                        </span>
                      </div>

                      <div className="mt-2 grid grid-cols-1 gap-2 text-xs text-slate-600 sm:grid-cols-2">
                        <p>Started: {formatDateTime(attempt.startedAt)}</p>
                        <p>Finished: {formatDateTime(attempt.finishedAt)}</p>
                      </div>

                      {attempt.outputSummary && (
                        <p className="mt-2 rounded-md bg-white/80 px-3 py-2 text-xs text-emerald-800 ring-1 ring-emerald-200">
                          {attempt.outputSummary}
                        </p>
                      )}
                      {attempt.errorMessage && (
                        <div className="mt-2 rounded-md bg-white/80 px-3 py-2 text-xs text-rose-800 ring-1 ring-rose-200">
                          <p className="font-medium">{attempt.errorMessage}</p>
                          {attempt.nextRetryAt && (
                            <p className="mt-1 text-[11px] text-orange-700">
                              Next automatic retry scheduled for {formatDateTime(attempt.nextRetryAt)}
                            </p>
                          )}
                        </div>
                      )}
                    </li>
                  );
                })}
              </ol>
            )}
          </div>
        </>
      )}

      {previewArtifactId && (
        <CsvPreviewModal artifactId={previewArtifactId} onClose={() => setPreviewArtifactId(null)} />
      )}

      <ConfirmDialog
        open={Boolean(confirmAction)}
        title={confirmAction === 'cancel' ? `Cancel Execution #${id}?` : `Manually Retry Execution #${id}?`}
        message={
          confirmAction === 'cancel'
            ? 'This will transition the execution to CANCELLED so no worker picks it up.'
            : 'This will re-queue the DEAD_LETTER execution to PENDING while keeping all previous attempt logs.'
        }
        variant={confirmAction === 'cancel' ? 'danger' : 'primary'}
        confirmLabel={confirmAction === 'cancel' ? 'Cancel Execution' : 'Queue Retry'}
        loading={busyAction}
        onConfirm={handleConfirm}
        onCancel={() => setConfirmAction(null)}
      />
    </div>
  );
}
