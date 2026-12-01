import { createBrowserRouter, Navigate, RouterProvider } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { ProtectedRoute } from './components/ProtectedRoute';
import { AppLayout } from './layouts/AppLayout';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { CreateJobPage } from './pages/CreateJobPage';
import { ManageJobsPage } from './pages/ManageJobsPage';
import { JobDetailsPage } from './pages/JobDetailsPage';
import { ExecutionDetailsPage } from './pages/ExecutionDetailsPage';
import { WorkersPage } from './pages/WorkersPage';
import { FailedJobsPage } from './pages/FailedJobsPage';

const router = createBrowserRouter([
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    element: <ProtectedRoute />,
    children: [
      {
        element: <AppLayout />,
        children: [
          {
            path: '/',
            element: <Navigate to="/dashboard" replace />,
          },
          {
            path: '/dashboard',
            element: <DashboardPage />,
            handle: {
              title: 'Dashboard',
              subtitle: 'Real-time scheduling metrics and worker availability',
              livePolling: true,
            },
          },
          {
            path: '/jobs/new',
            element: <CreateJobPage />,
            handle: {
              title: 'Create Job',
              subtitle: 'Define task payload, schedule, and retry policy',
              livePolling: false,
            },
          },
          {
            path: '/jobs',
            element: <ManageJobsPage />,
            handle: {
              title: 'Manage Jobs',
              subtitle: 'Browse, filter, reschedule, and trigger job definitions',
              livePolling: true,
            },
          },
          {
            path: '/jobs/:id',
            element: <JobDetailsPage />,
            handle: {
              title: 'Job Details',
              subtitle: 'Configuration, schedule, retry rules, and execution history',
              livePolling: true,
            },
          },
          {
            path: '/executions/:id',
            element: <ExecutionDetailsPage />,
            handle: {
              title: 'Execution Timeline',
              subtitle: 'Attempt logs, worker claims, and generated CSV reports',
              livePolling: true,
            },
          },
          {
            path: '/workers',
            element: <WorkersPage />,
            handle: {
              title: 'Workers',
              subtitle: 'Live worker node heartbeats and execution counters',
              livePolling: true,
            },
          },
          {
            path: '/failed-jobs',
            element: <FailedJobsPage />,
            handle: {
              title: 'Failed Jobs',
              subtitle: 'Dead-letter queue inspection and manual retry control',
              livePolling: true,
            },
          },
        ],
      },
    ],
  },
  {
    path: '*',
    element: <Navigate to="/dashboard" replace />,
  },
]);

export default function App() {
  return (
    <AuthProvider>
      <RouterProvider router={router} />
    </AuthProvider>
  );
}
