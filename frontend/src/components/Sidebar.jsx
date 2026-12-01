import { NavLink } from 'react-router-dom';
import {
  Activity,
  AlertOctagon,
  Briefcase,
  LayoutDashboard,
  PlusCircle,
  Server,
  Workflow,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';

const NAV_ITEMS = [
  { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/jobs/new', label: 'Create Job', icon: PlusCircle },
  { to: '/jobs', label: 'Manage Jobs', icon: Briefcase },
  { to: '/workers', label: 'Workers', icon: Server },
  { to: '/failed-jobs', label: 'Failed Jobs', icon: AlertOctagon },
];

export function Sidebar({ mobileOpen, onClose }) {
  const { user } = useAuth();

  const navContent = (
    <div className="flex h-full flex-col bg-navy-900 text-slate-200">
      <div className="flex h-16 items-center justify-between border-b border-slate-800 px-5">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-blue-600 text-white shadow-sm">
            <Workflow className="h-5 w-5" />
          </div>
          <div>
            <span className="text-base font-bold tracking-tight text-white">JobFlow</span>
            <p className="text-[10px] font-medium uppercase tracking-wider text-slate-400">
              Scheduler &amp; Retry
            </p>
          </div>
        </div>
        {onClose && (
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white lg:hidden"
            aria-label="Close navigation"
          >
            <X className="h-5 w-5" />
          </button>
        )}
      </div>

      <nav className="flex-1 space-y-1 px-3 py-5">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/jobs'}
              onClick={onClose}
              className={({ isActive }) =>
                `flex items-center gap-3 rounded-lg px-3.5 py-2.5 text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-blue-600 text-white shadow-sm'
                    : 'text-slate-300 hover:bg-slate-800/80 hover:text-white'
                }`
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span>{item.label}</span>
            </NavLink>
          );
        })}
      </nav>

      <div className="border-t border-slate-800 p-4 text-xs">
        <div className="rounded-lg bg-navy-800 p-3">
          <div className="flex items-center gap-2 font-medium text-slate-200">
            <Activity className="h-3.5 w-3.5 text-blue-400" />
            <span>Distributed Engine</span>
          </div>
          <p className="mt-1 text-[11px] leading-relaxed text-slate-400">
            PostgreSQL SKIP LOCKED coordination with lease recovery.
          </p>
          {user?.demoModeEnabled && (
            <span className="mt-2 inline-flex items-center rounded bg-amber-500/15 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-amber-300">
              Demo Mode Enabled
            </span>
          )}
        </div>
      </div>
    </div>
  );

  return (
    <>
      {/* Desktop fixed sidebar */}
      <aside className="hidden w-64 shrink-0 lg:block">{navContent}</aside>

      {/* Mobile slide-over drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div className="fixed inset-0 bg-slate-900/60" onClick={onClose} aria-hidden="true" />
          <aside className="relative z-50 w-64 max-w-[80vw] shadow-2xl">{navContent}</aside>
        </div>
      )}
    </>
  );
}
