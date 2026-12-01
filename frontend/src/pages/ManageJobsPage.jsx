import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  CalendarClock,
  Eye,
  Pause,
  Play,
  PlusCircle,
  RotateCcw,
  Search,
} from 'lucide-react';
import {
  listJobs,
  pauseJob,
  resumeJob,
  runJobNow,
} from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { usePolling } from '../hooks/usePolling';
import { DataTable } from '../components/DataTable';
import { ErrorAlert, SuccessAlert } from '../components/ErrorAlert';
import { ExecutionStatusBadge, JobTypeBadge, ScheduleBadge } from '../components/StatusBadge';
import { ScheduleModal } from '../components/ScheduleModal';
import { describeSchedule, formatDateTime, formatRelativeTime } from '../utils/formatters';

export function ManageJobsPage() {
  const navigate = useNavigate();

  const [search, setSearch] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [jobType, setJobType] = useState('');
  const [paused, setPaused] = useState('');
  const [page, setPage] = useState(0);

  const [data, setData] = useState({ items: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });
  const [loading, setLoading] = useState(true);
  const [busyJobId, setBusyJobId] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [editingJob, setEditingJob] = useState(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(search);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  const loadJobs = useCallback(async () => {
    try {
      const response = await listJobs({ search: debouncedSearch, jobType, paused, page, size: 10 });
      setData(response);
      setError('');
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load jobs.'));
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, jobType, paused, page]);

  useEffect(() => {
    setLoading(true);
    loadJobs();
  }, [loadJobs]);

  usePolling(loadJobs, 4500, true);

  const handleRunNow = async (job) => {
    setBusyJobId(job.id);
    setError('');
    setNotice('');
    try {
      const execution = await runJobNow(job.id);
      setNotice(
        `Triggered immediate execution #${execution.id} for "${job.name}" (status: ${execution.status}).`
      );
      await loadJobs();
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to trigger job.'));
    } finally {
      setBusyJobId(null);
    }
  };

  const handlePauseToggle = async (job) => {
    setBusyJobId(job.id);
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
      await loadJobs();
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to update job pause state.'));
    } finally {
      setBusyJobId(null);
    }
  };

  const columns = [
    {
      key: 'id',
      header: 'ID',
      render: (row) => <span className="font-mono text-xs font-semibold text-slate-700">#{row.id}</span>,
    },
    {
      key: 'name',
      header: 'Job Name',
      render: (row) => (
        <div className="min-w-[170px]">
          <Link to={`/jobs/${row.id}`} className="font-semibold text-slate-900 hover:text-blue-600">
            {row.name}
          </Link>
          <p className="mt-0.5 text-xs text-slate-500">
            Retries: {row.maxRetries} (delay {row.retryDelaySeconds}s)
          </p>
        </div>
      ),
    },
    {
      key: 'jobType',
      header: 'Type',
      render: (row) => <JobTypeBadge jobType={row.jobType} />,
    },
    {
      key: 'schedule',
      header: 'Schedule',
      render: (row) => (
        <div className="space-y-1">
          <ScheduleBadge scheduleType={row.scheduleType} paused={row.paused} />
          <p className="text-xs text-slate-500">{describeSchedule(row)}</p>
        </div>
      ),
    },
    {
      key: 'latestStatus',
      header: 'Latest Execution',
      render: (row) => (
        <div className="space-y-1">
          <ExecutionStatusBadge status={row.latestStatus} />
          {row.latestExecutionId && (
            <p className="text-[11px] text-slate-500">
              <Link to={`/executions/${row.latestExecutionId}`} className="font-mono text-blue-600 hover:underline">
                Exec #{row.latestExecutionId}
              </Link>
              {row.latestAttemptCount !== null
                ? ` • ${row.latestAttemptCount}/${row.latestMaxTotalAttempts} attempts`
                : ''}
              {row.latestWorkerId ? ` • ${row.latestWorkerId}` : ''}
            </p>
          )}
        </div>
      ),
    },
    {
      key: 'nextRunAt',
      header: 'Next Run',
      render: (row) =>
        row.nextRunAt ? (
          <div className="whitespace-nowrap text-xs">
            <p className="font-medium text-slate-700">{formatRelativeTime(row.nextRunAt)}</p>
            <p className="text-[11px] text-slate-400">{formatDateTime(row.nextRunAt)}</p>
          </div>
        ) : (
          <span className="text-xs text-slate-400">—</span>
        ),
    },
    {
      key: 'actions',
      header: 'Actions',
      render: (row) => {
        const isRecurring = row.scheduleType === 'INTERVAL' || row.scheduleType === 'DAILY';
        const isBusy = busyJobId === row.id;
        return (
          <div className="flex flex-wrap items-center gap-1.5" onClick={(e) => e.stopPropagation()}>
            <Link
              to={`/jobs/${row.id}`}
              className="inline-flex items-center gap-1 whitespace-nowrap rounded-md border border-slate-300 bg-white px-2 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
              title="View details & executions"
            >
              <Eye className="h-3.5 w-3.5" />
              Details
            </Link>
            <button
              type="button"
              disabled={isBusy}
              onClick={() => handleRunNow(row)}
              className="inline-flex items-center gap-1 whitespace-nowrap rounded-md border border-blue-200 bg-blue-50 px-2 py-1 text-xs font-medium text-blue-700 hover:bg-blue-100 disabled:opacity-50"
              title="Queue an immediate execution"
            >
              <Play className="h-3.5 w-3.5" />
              Run Now
            </button>
            <button
              type="button"
              disabled={isBusy}
              onClick={() => setEditingJob(row)}
              className="inline-flex items-center gap-1 whitespace-nowrap rounded-md border border-slate-300 bg-white px-2 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              title="Update schedule"
            >
              <CalendarClock className="h-3.5 w-3.5" />
              Schedule
            </button>
            {isRecurring && (
              <button
                type="button"
                disabled={isBusy}
                onClick={() => handlePauseToggle(row)}
                className={`inline-flex items-center gap-1 whitespace-nowrap rounded-md border px-2 py-1 text-xs font-medium disabled:opacity-50 ${
                  row.paused
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                    : 'border-amber-200 bg-amber-50 text-amber-800 hover:bg-amber-100'
                }`}
              >
                {row.paused ? <RotateCcw className="h-3.5 w-3.5" /> : <Pause className="h-3.5 w-3.5" />}
                {row.paused ? 'Resume' : 'Pause'}
              </button>
            )}
          </div>
        );
      },
    },
  ];

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-bold text-slate-900">Manage Jobs</h2>
          <p className="text-sm text-slate-500">
            Search, filter, reschedule, pause/resume recurring schedules, and inspect execution runs.
          </p>
        </div>
        <Link
          to="/jobs/new"
          className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-blue-700"
        >
          <PlusCircle className="h-4 w-4" />
          Create Job
        </Link>
      </div>

      <ErrorAlert message={error} onDismiss={() => setError('')} />
      <SuccessAlert message={notice} onDismiss={() => setNotice('')} />

      {/* Search & Filter Bar */}
      <div className="grid grid-cols-1 gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:grid-cols-4">
        <div className="relative sm:col-span-2">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            placeholder="Search jobs by name..."
            className="block w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
          />
        </div>
        <select
          aria-label="Filter by job type"
          value={jobType}
          onChange={(e) => {
            setJobType(e.target.value);
            setPage(0);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
        >
          <option value="">All Job Types</option>
          <option value="GENERATE_REPORT">Generate CSV Report</option>
          <option value="HEALTH_CHECK">Website Health Check</option>
          <option value="SEND_EMAIL">Send Email</option>
        </select>
        <select
          aria-label="Filter by schedule state"
          value={paused}
          onChange={(e) => {
            setPaused(e.target.value);
            setPage(0);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
        >
          <option value="">All States</option>
          <option value="false">Active Only</option>
          <option value="true">Paused Only</option>
        </select>
      </div>

      <DataTable
        columns={columns}
        rows={data.items}
        loading={loading}
        pagination={data}
        onPageChange={(nextPage) => setPage(nextPage)}
        emptyTitle="No matching jobs"
        emptyDescription="Create a new job or adjust your search filters."
        emptyAction={
          <Link
            to="/jobs/new"
            className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-700"
          >
            <PlusCircle className="h-4 w-4" />
            Create Job
          </Link>
        }
        onRowClick={(row) => navigate(`/jobs/${row.id}`)}
      />

      <ScheduleModal
        job={editingJob}
        onClose={() => setEditingJob(null)}
        onSaved={(updated) => {
          setEditingJob(null);
          setNotice(`Updated schedule for "${updated.name}".`);
          loadJobs();
        }}
      />
    </div>
  );
}
