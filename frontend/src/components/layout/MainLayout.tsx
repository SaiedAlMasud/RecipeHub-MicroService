import { Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../../features/auth/AuthContext';
import { SiteFooter } from './SiteFooter';
import { SiteHeader, type HeaderActiveRoute } from './SiteHeader';

function resolveActiveRoute(pathname: string): HeaderActiveRoute {
  if (pathname === '/') return 'home';
  if (pathname.startsWith('/recipes')) return 'recipes';
  if (pathname.startsWith('/dashboard')) return 'kitchen';
  return 'none';
}

export function MainLayout() {
  const { pathname } = useLocation();
  const active = resolveActiveRoute(pathname);
  const { status, user } = useAuth();

  return (
    <div className="flex min-h-screen flex-col bg-page text-ink">
      <SiteHeader user={status === 'authenticated'} profile={user} active={active} />
      <main className="flex-1">
        <Outlet />
      </main>
      <SiteFooter />
    </div>
  );
}
