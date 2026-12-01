import { useState } from 'react';
import { Outlet, useMatches } from 'react-router-dom';
import { Sidebar } from '../components/Sidebar';
import { Header } from '../components/Header';

export function AppLayout() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const matches = useMatches();
  const activeHandle = [...matches].reverse().find((m) => m.handle)?.handle || {};

  return (
    <div className="flex min-h-screen bg-slate-50">
      <Sidebar mobileOpen={mobileOpen} onClose={() => setMobileOpen(false)} />
      <div className="flex min-w-0 flex-1 flex-col">
        <Header
          title={activeHandle.title || 'JobFlow'}
          subtitle={activeHandle.subtitle}
          livePolling={Boolean(activeHandle.livePolling)}
          onMenuClick={() => setMobileOpen(true)}
        />
        <main className="mx-auto w-full max-w-7xl flex-1 p-4 sm:p-6 lg:p-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
