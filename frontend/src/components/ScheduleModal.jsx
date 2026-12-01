import { useEffect, useState } from 'react';
import { CalendarClock, X } from 'lucide-react';
import { updateJobSchedule } from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { ErrorAlert } from './ErrorAlert';
import { defaultFutureLocalInput, localInputToUtcIso, utcIsoToLocalInput } from '../utils/formatters';

export function ScheduleModal({ job, onClose, onSaved }) {
  const [scheduleType, setScheduleType] = useState('INTERVAL');
  const [scheduledAtLocal, setScheduledAtLocal] = useState(defaultFutureLocalInput(5));
  const [intervalSeconds, setIntervalSeconds] = useState(60);
  const [dailyTime, setDailyTime] = useState('09:00');
  const [maxRetries, setMaxRetries] = useState(2);
  const [retryDelaySeconds, setRetryDelaySeconds] = useState(10);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!job) return;
    setScheduleType(job.scheduleType === 'IMMEDIATE' ? 'INTERVAL' : job.scheduleType);
    setScheduledAtLocal(job.scheduledAt ? utcIsoToLocalInput(job.scheduledAt) : defaultFutureLocalInput(5));
    setIntervalSeconds(job.intervalSeconds || 60);
    setDailyTime(job.dailyTime || '09:00');
    setMaxRetries(job.maxRetries ?? 2);
    setRetryDelaySeconds(job.retryDelaySeconds ?? 10);
    setError('');
  }, [job]);

  if (!job) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    let scheduledAtUtc = null;
    if (scheduleType === 'ONCE') {
      scheduledAtUtc = localInputToUtcIso(scheduledAtLocal);
      if (!scheduledAtUtc) {
        setError('Please choose a valid future date and time.');
        return;
      }
    }

    setSaving(true);
    try {
      const updated = await updateJobSchedule(job.id, {
        scheduleType,
        scheduledAt: scheduleType === 'ONCE' ? scheduledAtUtc : null,
        intervalSeconds: scheduleType === 'INTERVAL' ? Number(intervalSeconds) : null,
        dailyTime: scheduleType === 'DAILY' ? dailyTime : null,
        maxRetries: Number(maxRetries),
        retryDelaySeconds: Number(retryDelaySeconds),
      });
      onSaved(updated);
    } catch (err) {
      setError(extractErrorMessage(err, 'Unable to update job schedule.'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-sm">
      <div className="w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-100 pb-4">
          <div className="flex items-center gap-2.5">
            <CalendarClock className="h-5 w-5 text-blue-600" />
            <div>
              <h3 className="text-base font-semibold text-slate-900">Update Schedule</h3>
              <p className="text-xs text-slate-500">
                Job #{job.id}: {job.name}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
            aria-label="Close modal"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-5 space-y-4">
          <ErrorAlert message={error} onDismiss={() => setError('')} />

          <div>
            <label className="block text-xs font-semibold uppercase text-slate-700">Schedule Type</label>
            <select
              value={scheduleType}
              onChange={(e) => setScheduleType(e.target.value)}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
            >
              <option value="ONCE">Run Once (ONCE)</option>
              <option value="INTERVAL">Recurring Interval (INTERVAL)</option>
              <option value="DAILY">Daily at UTC Time (DAILY)</option>
            </select>
            <p className="mt-1 text-[11px] text-slate-500">
              Note: Immediate one-off runs use the Run Now action instead of editing the schedule.
            </p>
          </div>

          {scheduleType === 'ONCE' && (
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-700">
                Scheduled Date &amp; Time (Local → UTC)
              </label>
              <input
                type="datetime-local"
                required
                value={scheduledAtLocal}
                onChange={(e) => setScheduledAtLocal(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
          )}

          {scheduleType === 'INTERVAL' && (
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-700">
                Interval Seconds (5 – 86400)
              </label>
              <input
                type="number"
                min={5}
                max={86400}
                required
                value={intervalSeconds}
                onChange={(e) => setIntervalSeconds(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
          )}

          {scheduleType === 'DAILY' && (
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-700">
                Daily Time (HH:mm UTC)
              </label>
              <input
                type="time"
                required
                value={dailyTime}
                onChange={(e) => setDailyTime(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
          )}

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-700">Max Retries</label>
              <input
                type="number"
                min={0}
                max={20}
                value={maxRetries}
                onChange={(e) => setMaxRetries(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-700">Retry Delay (s)</label>
              <input
                type="number"
                min={1}
                max={86400}
                value={retryDelaySeconds}
                onChange={(e) => setRetryDelaySeconds(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
              />
            </div>
          </div>

          <div className="flex justify-end gap-3 pt-3">
            <button
              type="button"
              disabled={saving}
              onClick={onClose}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-blue-700 disabled:opacity-50"
            >
              {saving ? 'Saving...' : 'Save Schedule'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
