import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Activity, Cpu, Server } from 'lucide-react';
import { listWorkers } from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { usePolling } from '../hooks/usePolling';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { ErrorAlert } from '../components/ErrorAlert';
import { EmptyState } from '../components/EmptyState';
import { WorkerStatusBadge } from '../components/StatusBadge';
import { StatCard } from '../components/StatCard';
import { formatDateTime, formatRelativeTime } from '../utils/formatters';

export function WorkersPage() {
  const [workers, setWorkers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadWorkers = useCallback(async () => {
    try {
      const data = await listWorkers();
      setWorkers(data);
      setError('');
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to fetch worker nodes.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadWorkers();
  }, [loadWorkers]);

  usePolling(loadWorkers, 3000, true);

  if (loading && workers.length === 0) {
    return <LoadingSpinner label="Loading worker nodes..." />;
  }

  const onlineCount = workers.filter((w) => w.status === 'ONLINE').length;
  const offlineCount = workers.length - onlineCount;
  const totalCompleted = workers.reduce((sum, w) => sum + (w.completedCount || 0), 0);
  const totalFailed = workers.reduce((sum, w) => sum + (w.failedCount || 0), 0);

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-xl font-bold text-slate-900">Worker Nodes</h2>
        <p className="text-sm text-slate-500">
          Live PostgreSQL heartbeat monitoring for independent worker JVM processes.
        </p>
      </div>

      <ErrorAlert message={error} onDismiss={() => setError('')} />

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard title="Registered Workers" value={workers.length} icon={Server} accent="blue" />
        <StatCard
          title="Online Workers"
          value={onlineCount}
          subtitle={`${offlineCount} offline`}
          icon={Activity}
          accent={onlineCount > 0 ? 'emerald' : 'amber'}
        />
        <StatCard title="Completed Jobs" value={totalCompleted} icon={Cpu} accent="indigo" />
        <StatCard title="Failed Attempts" value={totalFailed} icon={Server} accent="rose" />
      </div>

      {workers.length === 0 ? (
        <EmptyState
          icon={Server}
          title="No worker nodes registered"
          description="Start worker-1 or worker-2 using scripts/start-worker.ps1 to see live heartbeats here."
        />
      ) : (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {workers.map((worker) => (
            <div
              key={worker.workerId}
              className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition-shadow hover:shadow-md"
            >
              <div className="flex items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2.5">
                    <span className="rounded-md bg-navy-900 px-2.5 py-1 font-mono text-xs font-bold text-white">
                      {worker.workerId}
                    </span>
                    <WorkerStatusBadge status={worker.status} />
                  </div>
                  <p className="mt-2 text-xs text-slate-500">
                    Host: <strong className="text-slate-700">{worker.hostName}</strong> • PID:{' '}
                    <span className="font-mono text-slate-700">{worker.processPid ?? '—'}</span>
                  </p>
                </div>
                <div className="text-right text-xs">
                  <p className="font-semibold text-slate-700">
                    Heartbeat: {formatRelativeTime(worker.lastHeartbeatAt)}
                  </p>
                  <p className="text-[11px] text-slate-400">{formatDateTime(worker.lastHeartbeatAt)}</p>
                </div>
              </div>

              <div className="mt-4 grid grid-cols-3 gap-3 border-t border-slate-100 pt-4 text-xs">
                <div>
                  <p className="text-slate-500">Current Execution</p>
                  {worker.currentExecutionId ? (
                    <Link
                      to={`/executions/${worker.currentExecutionId}`}
                      className="mt-0.5 inline-block font-mono font-semibold text-blue-600 hover:underline"
                    >
                      Exec #{worker.currentExecutionId}
                    </Link>
                  ) : (
                    <p className="mt-0.5 font-medium text-slate-700">Idle</p>
                  )}
                </div>
                <div>
                  <p className="text-slate-500">Completed</p>
                  <p className="mt-0.5 font-semibold text-emerald-700">{worker.completedCount}</p>
                </div>
                <div>
                  <p className="text-slate-500">Failed Attempts</p>
                  <p className="mt-0.5 font-semibold text-rose-700">{worker.failedCount}</p>
                </div>
              </div>

              <p className="mt-3 text-[11px] text-slate-400">
                Started at {formatDateTime(worker.startedAt)}
              </p>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
