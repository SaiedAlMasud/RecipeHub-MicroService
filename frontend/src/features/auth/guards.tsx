import type { PropsWithChildren } from 'react';
import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { LoadingState } from '../../components/ui/LoadingState';
import { useAuth } from './AuthContext';

export function RequireAuth({ children }: PropsWithChildren) {
  const { status } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return (
      <div className="page-container py-20">
        <LoadingState variant="page" label="Checking your session" />
      </div>
    );
  }
  if (status === 'guest') {
    const target = `${location.pathname}${location.search}`;
    return (
      <Navigate
        to={`/login?redirect=${encodeURIComponent(target)}`}
        replace
      />
    );
  }
  return children ?? <Outlet />;
}

export function GuestOnly({ children }: PropsWithChildren) {
  const { status } = useAuth();

  if (status === 'loading') {
    return (
      <div className="page-container py-20">
        <LoadingState variant="page" label="Checking your session" />
      </div>
    );
  }
  if (status === 'authenticated') {
    return <Navigate to="/dashboard" replace />;
  }
  return children ?? <Outlet />;
}
