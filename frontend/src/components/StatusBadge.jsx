import {
  CheckCircle2,
  Clock,
  Loader2,
  Mail,
  FileSpreadsheet,
  Globe,
  PauseCircle,
  RotateCw,
  Skull,
  Ban,
  CalendarClock,
  Wifi,
  WifiOff,
} from 'lucide-react';
import { JOB_TYPE_LABELS, SCHEDULE_TYPE_LABELS } from '../utils/formatters';

const EXECUTION_STYLES = {
  SCHEDULED: {
    classes: 'bg-indigo-50 text-indigo-700 border-indigo-200',
    icon: CalendarClock,
    label: 'Scheduled',
  },
  PENDING: {
    classes: 'bg-amber-50 text-amber-700 border-amber-200',
    icon: Clock,
    label: 'Pending',
  },
  RUNNING: {
    classes: 'bg-blue-50 text-blue-700 border-blue-200',
    icon: Loader2,
    spin: true,
    label: 'Running',
  },
  RETRY_WAIT: {
    classes: 'bg-orange-50 text-orange-700 border-orange-200',
    icon: RotateCw,
    label: 'Retry Wait',
  },
  SUCCESS: {
    classes: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    icon: CheckCircle2,
    label: 'Success',
  },
  DEAD_LETTER: {
    classes: 'bg-rose-50 text-rose-700 border-rose-200',
    icon: Skull,
    label: 'Dead Letter',
  },
  CANCELLED: {
    classes: 'bg-slate-100 text-slate-600 border-slate-200',
    icon: Ban,
    label: 'Cancelled',
  },
};

export function ExecutionStatusBadge({ status }) {
  if (!status) {
    return (
      <span className="inline-flex items-center whitespace-nowrap rounded-full border border-slate-200 bg-slate-50 px-2.5 py-0.5 text-xs font-medium text-slate-500">
        No Runs Yet
      </span>
    );
  }
  const config = EXECUTION_STYLES[status] || {
    classes: 'bg-slate-100 text-slate-700 border-slate-200',
    icon: Clock,
    label: status,
  };
  const Icon = config.icon;
  return (
    <span
      className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-medium ${config.classes}`}
    >
      <Icon className={`h-3.5 w-3.5 ${config.spin ? 'animate-spin' : ''}`} />
      {config.label}
    </span>
  );
}

export function JobTypeBadge({ jobType }) {
  const icons = {
    SEND_EMAIL: Mail,
    GENERATE_REPORT: FileSpreadsheet,
    HEALTH_CHECK: Globe,
  };
  const styles = {
    SEND_EMAIL: 'bg-sky-50 text-sky-700 border-sky-200',
    GENERATE_REPORT: 'bg-violet-50 text-violet-700 border-violet-200',
    HEALTH_CHECK: 'bg-teal-50 text-teal-700 border-teal-200',
  };
  const Icon = icons[jobType] || Globe;
  return (
    <span
      className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-md border px-2 py-0.5 text-xs font-medium ${
        styles[jobType] || 'bg-slate-100 text-slate-700 border-slate-200'
      }`}
    >
      <Icon className="h-3.5 w-3.5" />
      {JOB_TYPE_LABELS[jobType] || jobType}
    </span>
  );
}

export function ScheduleBadge({ scheduleType, paused }) {
  if (paused) {
    return (
      <span className="inline-flex items-center gap-1 whitespace-nowrap rounded-full border border-amber-200 bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800">
        <PauseCircle className="h-3.5 w-3.5" />
        Paused ({SCHEDULE_TYPE_LABELS[scheduleType] || scheduleType})
      </span>
    );
  }
  return (
    <span className="inline-flex items-center whitespace-nowrap rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
      {SCHEDULE_TYPE_LABELS[scheduleType] || scheduleType}
    </span>
  );
}

export function WorkerStatusBadge({ status }) {
  const online = status === 'ONLINE';
  return (
    <span
      className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
        online
          ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
          : 'border-slate-200 bg-slate-100 text-slate-600'
      }`}
    >
      {online ? (
        <>
          <span className="relative flex h-2 w-2">
            <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-75" />
            <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-500" />
          </span>
          <Wifi className="h-3.5 w-3.5" />
          ONLINE
        </>
      ) : (
        <>
          <WifiOff className="h-3.5 w-3.5" />
          OFFLINE
        </>
      )}
    </span>
  );
}
