import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Activity,
  Briefcase,
  CalendarClock,
  CheckCircle2,
  Clock,
  FileSpreadsheet,
  Percent,
  Play,
  PlusCircle,
  RotateCw,
  Server,
  Skull,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { getDashboardStats, listWorkers } from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { usePolling } from '../hooks/usePolling';
import { StatCard } from '../components/StatCard';
import { ErrorAlert } from '../components/ErrorAlert';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { DataTable } from '../components/DataTable';
import { ExecutionStatusBadge, JobTypeBadge, WorkerStatusBadge } from '../components/StatusBadge';
import { CsvPreviewModal } from '../components/CsvPreviewModal';
import { formatDateTime, formatRelativeTime } from '../utils/formatters';

const CHART_COLORS = {
  SCHEDULED: '#6366f1',
  PENDING: '#f59e0b',
  RUNNING: '#2563eb',
  RETRY_WAIT: '#f97316',
  SUCCESS: '#10b981',
  DEAD_LETTER: '#e11d48',
  CANCELLED: '#64748b',
};

export function DashboardPage() {
  const navigate = useNavigate();
  const [stats, setStats] = useState(null);
  const [workers, setWorkers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [previewArtifactId, setPreviewArtifactId] = useState(null);

  const loadDashboard = useCallback(async () => {
    try {
      const [statsData, workerList] = await Promise.all([getDashboardStats(), listWorkers()]);
      setStats(statsData);
      setWorkers(workerList);
      setError('');
    } catch (err) {
      setError(extractErrorMessage(err, 'Unable to load dashboard metrics.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  usePolling(loadDashboard, 4000, true);

  if (loading && !stats) {
    return <LoadingSpinner label="Loading live dashboard..." />;
  }

  const recentColumns = [
    {
      key: 'id',
      header: 'Exec ID',
      render: (row) => <span className="font-mono text-xs font-semibold text-slate-800">#{row.id}</span>,
    },
    {
      key: 'jobName',
      header: 'Job',
      render: (row) => (
        <div className="min-w-[160px]">
          <Link
            to={`/jobs/${row.jobId}`}
            onClick={(e) => e.stopPropagation()}
            className="font-medium text-slate-900 hover:text-blue-600"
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
      key: 'createdAt',
      header: 'Created',
      render: (row) => (
        <span className="whitespace-nowrap text-xs text-slate-500" title={formatDateTime(row.createdAt)}>
          {formatRelativeTime(row.createdAt)}
        </span>
      ),
    },
    {
      key: 'actions',
      header: 'Output',
      render: (row) =>
        row.artifacts && row.artifacts.length > 0 ? (
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              setPreviewArtifactId(row.artifacts[0].id);
            }}
            className="inline-flex items-center gap-1 rounded-md border border-violet-200 bg-violet-50 px-2.5 py-1 text-xs font-medium text-violet-700 hover:bg-violet-100"
          >
            <FileSpreadsheet className="h-3.5 w-3.5" />
            CSV
          </button>
        ) : (
          <span className="text-xs text-slate-400">—</span>
        ),
    },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-bold text-slate-900">System Overview</h2>
          <p className="text-sm text-slate-500">
            Real-time job definitions, execution pipeline states, and active worker pool.
          </p>
        </div>
        <Link
          to="/jobs/new"
          className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition-colors hover:bg-blue-700"
        >
          <PlusCircle className="h-4 w-4" />
          Create Job
        </Link>
      </div>

      <ErrorAlert message={error} onDismiss={() => setError('')} />

      {stats && (
        <>
          {/* Section 1: Job Definitions & Fleet */}
          <div>
            <p className="mb-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
              Job Definitions &amp; Worker Fleet
            </p>
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <StatCard
                title="Total Job Definitions"
                value={stats.totalJobs}
                subtitle={`${stats.activeRecurringJobs} active recurring schedule(s)`}
                icon={Briefcase}
                accent="blue"
              />
              <StatCard
                title="Total Executions"
                value={stats.totalExecutions}
                subtitle={`${stats.cancelledExecutions} cancelled`}
                icon={Activity}
                accent="indigo"
              />
              <StatCard
                title="Success Rate"
                value={`${stats.successRatePercent}%`}
                subtitle={`${stats.successExecutions} succeeded vs ${stats.failedExecutions} failed`}
                icon={Percent}
                accent="emerald"
              />
              <StatCard
                title="Active Workers"
                value={`${stats.activeWorkers} / ${stats.totalWorkers}`}
                subtitle={stats.activeWorkers > 0 ? 'Accepting queued executions' : 'No workers currently online'}
                icon={Server}
                accent={stats.activeWorkers > 0 ? 'emerald' : 'amber'}
              />
            </div>
          </div>

          {/* Section 2: Execution Lifecycle Counts */}
          <div>
            <p className="mb-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
              Execution Lifecycle Breakdown
            </p>
            <div className="grid grid-cols-2 gap-4 md:grid-cols-3 lg:grid-cols-6">
              <StatCard title="Scheduled" value={stats.scheduledExecutions} icon={CalendarClock} accent="indigo" />
              <StatCard title="Pending" value={stats.pendingExecutions} icon={Clock} accent="amber" />
              <StatCard title="Running" value={stats.runningExecutions} icon={Play} accent="blue" />
              <StatCard title="Retry Wait" value={stats.retryWaitExecutions} icon={RotateCw} accent="amber" />
              <StatCard title="Succeeded" value={stats.successExecutions} icon={CheckCircle2} accent="emerald" />
              <StatCard title="Dead Letter" value={stats.failedExecutions} icon={Skull} accent="rose" />
            </div>
          </div>

          {/* Section 3: Chart & Worker Availability */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm lg:col-span-2">
              <div className="mb-4 flex items-center justify-between">
                <div>
                  <h3 className="text-base font-semibold text-slate-900">Executions by Status</h3>
                  <p className="text-xs text-slate-500">Live counts across all job execution records</p>
                </div>
              </div>
              <div className="h-72 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={stats.executionChart || []} margin={{ top: 10, right: 12, left: -12, bottom: 5 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis
                      dataKey="status"
                      interval={0}
                      tickFormatter={(val) =>
                        ({
                          SCHEDULED: 'Scheduled',
                          PENDING: 'Pending',
                          RUNNING: 'Running',
                          RETRY_WAIT: 'Retry Wait',
                          SUCCESS: 'Success',
                          DEAD_LETTER: 'Dead Letter',
                          CANCELLED: 'Cancelled',
                        }[val] || val)
                      }
                      tick={{ fontSize: 11, fill: '#475569' }}
                      axisLine={{ stroke: '#cbd5e1' }}
                      tickLine={false}
                    />
                    <YAxis
                      allowDecimals={false}
                      tick={{ fontSize: 11, fill: '#475569' }}
                      axisLine={false}
                      tickLine={false}
                    />
                    <Tooltip
                      cursor={{ fill: '#f1f5f9' }}
                      contentStyle={{
                        borderRadius: '8px',
                        border: '1px solid #e2e8f0',
                        fontSize: '12px',
                      }}
                    />
                    <Bar dataKey="count" radius={[6, 6, 0, 0]} maxBarSize={44}>
                      {(stats.executionChart || []).map((entry) => (
                        <Cell key={entry.status} fill={CHART_COLORS[entry.status] || '#2563eb'} />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="mb-4 flex items-center justify-between">
                <div>
                  <h3 className="text-base font-semibold text-slate-900">Worker Availability</h3>
                  <p className="text-xs text-slate-500">Heartbeat status from PostgreSQL</p>
                </div>
                <Link to="/workers" className="text-xs font-semibold text-blue-600 hover:text-blue-700">
                  View all
                </Link>
              </div>

              {workers.length === 0 ? (
                <p className="py-8 text-center text-xs text-slate-500">
                  No workers have registered yet. Start worker-1 or worker-2 to process jobs.
                </p>
              ) : (
                <div className="space-y-3">
                  {workers.map((worker) => (
                    <div
                      key={worker.workerId}
                      className="flex items-center justify-between rounded-lg border border-slate-100 bg-slate-50 p-3"
                    >
                      <div className="min-w-0">
                        <p className="truncate font-mono text-xs font-semibold text-slate-900">
                          {worker.workerId}
                        </p>
                        <p className="mt-0.5 text-[11px] text-slate-500">
                          {worker.completedCount} ok • {worker.failedCount} err •{' '}
                          {formatRelativeTime(worker.lastHeartbeatAt)}
                        </p>
                      </div>
                      <WorkerStatusBadge status={worker.status} />
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          {/* Section 4: Recent Executions */}
          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-semibold text-slate-900">Recent Executions</h3>
                <p className="text-xs text-slate-500">Latest 10 execution runs across all jobs (click row for timeline)</p>
              </div>
              <Link to="/jobs" className="text-xs font-semibold text-blue-600 hover:text-blue-700">
                Manage Jobs →
              </Link>
            </div>
            <DataTable
              columns={recentColumns}
              rows={stats.recentExecutions || []}
              emptyTitle="No executions yet"
              emptyDescription="Create a job to trigger your first distributed execution."
              onRowClick={(row) => navigate(`/executions/${row.id}`)}
            />
          </div>
        </>
      )}

      {previewArtifactId && (
        <CsvPreviewModal artifactId={previewArtifactId} onClose={() => setPreviewArtifactId(null)} />
      )}
    </div>
  );
}
