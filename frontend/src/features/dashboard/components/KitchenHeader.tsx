import { Link } from 'react-router-dom';
import { Avatar } from '../../../components/ui/Avatar';
import { useAuth } from '../../auth/AuthContext';

export interface KitchenHeaderProps {
  description?: string;
}

export function KitchenHeader({
  description = 'Manage the recipes you have shared and saved.',
}: KitchenHeaderProps) {
  const { user } = useAuth();
  if (!user) return null;

  return (
    <section className="mx-auto flex max-w-[1280px] flex-wrap items-center justify-between gap-x-10 gap-y-7 px-[clamp(20px,4vw,48px)] pt-12 pb-10">
      <div className="flex min-w-0 items-center gap-6">
        <Avatar src={user.avatarUrl} name={user.displayName} size="lg" className="!h-[88px] !w-[88px] !text-[28px]" />
        <div className="flex min-w-0 flex-col gap-2">
          <h1 className="m-0 font-display text-[clamp(36px,4.4vw,60px)] leading-none font-medium tracking-[-0.035em]">
            Your kitchen
          </h1>
          <p className="m-0 text-[16px] text-muted">{description}</p>
        </div>
      </div>
      <div className="flex flex-wrap gap-3">
        <Link
          to="/dashboard/profile"
          className="inline-flex min-h-12 items-center rounded-pill border border-line bg-surface px-6 text-[15px] font-medium text-ink no-underline hover:border-ink"
        >
          Edit profile
        </Link>
        <Link
          to="/recipes/new"
          className="inline-flex min-h-12 items-center gap-2 rounded-pill bg-accent px-6 text-[15px] font-medium text-white no-underline hover:bg-accent-hover"
        >
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
            <path d="M12 5v14M5 12h14" />
          </svg>
          New recipe
        </Link>
      </div>
    </section>
  );
}
