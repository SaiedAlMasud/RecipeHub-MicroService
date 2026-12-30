import { Link } from 'react-router-dom';
import type { UserProfile } from '../../types/api';
import { Avatar } from '../ui/Avatar';
import { Logo } from '../ui/Logo';

export type HeaderActiveRoute = 'home' | 'recipes' | 'kitchen' | 'none';

interface SiteHeaderProps {
  user?: boolean;
  profile?: UserProfile | null;
  active?: HeaderActiveRoute;
}

const activeLinkClass =
  'inline-flex min-h-11 items-center px-0 py-3.5 font-semibold text-ink shadow-[inset_0_-2px_0_var(--color-accent)]';
const inactiveLinkClass =
  'inline-flex min-h-11 items-center px-0 py-3.5 text-ink opacity-75 hover:opacity-100';

export function SiteHeader({
  user = false,
  profile = null,
  active = 'none',
}: SiteHeaderProps) {
  const linkClass = (route: HeaderActiveRoute) =>
    active === route ? activeLinkClass : inactiveLinkClass;

  return (
    <header className="w-full bg-page text-ink">
      <div className="page-container flex min-h-[76px] flex-wrap items-center justify-between gap-x-8 gap-y-2">
        <Logo />

        <nav
          aria-label="Primary navigation"
          className="flex flex-wrap items-center gap-x-7 text-[15px]"
        >
          <Link
            to="/"
            className={linkClass('home')}
            aria-current={active === 'home' ? 'page' : undefined}
          >
            Home
          </Link>
          <Link
            to="/recipes"
            className={linkClass('recipes')}
            aria-current={active === 'recipes' ? 'page' : undefined}
          >
            Recipes
          </Link>
          {user && (
            <Link
              to="/dashboard"
              className={linkClass('kitchen')}
              aria-current={active === 'kitchen' ? 'page' : undefined}
            >
              My kitchen
            </Link>
          )}
        </nav>

        <div className="flex flex-wrap items-center gap-x-3 gap-y-2 text-[15px]">
          {!user && (
            <>
              <Link
                to="/login"
                className="inline-flex min-h-11 items-center px-4 py-3 text-ink no-underline transition-opacity hover:opacity-75"
              >
                Log in
              </Link>
              <Link
                to="/register"
                className="inline-flex min-h-11 items-center rounded-pill bg-ink px-5.5 font-medium text-page no-underline hover:bg-ink/90"
              >
                Register
              </Link>
            </>
          )}

          {user && (
            <>
              <Link
                to="/recipes/new"
                className="inline-flex min-h-11 items-center gap-2 rounded-pill bg-accent px-5 font-medium text-white no-underline hover:bg-accent-hover"
              >
                <svg
                  width="16"
                  height="16"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                  aria-hidden="true"
                >
                  <path d="M12 5v14M5 12h14" />
                </svg>
                New recipe
              </Link>
              <Link
                to="/dashboard/profile"
                aria-label="Your account"
                title={profile?.displayName ?? 'Your account'}
                className="inline-flex h-11 w-11 items-center justify-center overflow-hidden rounded-full border border-line bg-surface text-ink"
              >
                {profile ? (
                  <Avatar
                    src={profile.avatarUrl}
                    name={profile.displayName}
                    size="sm"
                  />
                ) : (
                  <svg
                    width="20"
                    height="20"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.7"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <circle cx="12" cy="8" r="4" />
                    <path d="M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6" />
                  </svg>
                )}
              </Link>
            </>
          )}
        </div>
      </div>
    </header>
  );
}
