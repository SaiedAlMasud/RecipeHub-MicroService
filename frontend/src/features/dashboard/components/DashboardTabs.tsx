import { Link } from 'react-router-dom';

export type DashboardTab = 'recipes' | 'saved' | 'profile';

export interface DashboardTabsProps {
  active: DashboardTab;
  myRecipeCount?: number | null;
  savedCount?: number | null;
}

export function DashboardTabs({ active, myRecipeCount, savedCount }: DashboardTabsProps) {
  const base = 'inline-flex items-center gap-1.5 py-3.5 text-[16px] no-underline';
  const activeClass = `${base} font-semibold text-ink shadow-[inset_0_-2px_0_var(--color-accent)]`;
  const inactiveClass = `${base} text-ink/70 hover:text-ink`;

  return (
    <section className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)]">
      <nav aria-label="Dashboard sections" className="flex flex-wrap gap-x-8 border-b border-line">
        <Link
          to="/dashboard"
          aria-label={typeof myRecipeCount === 'number' ? `My recipes, ${myRecipeCount}` : undefined}
          aria-current={active === 'recipes' ? 'page' : undefined}
          className={active === 'recipes' ? activeClass : inactiveClass}
        >
          My recipes
          {typeof myRecipeCount === 'number' && (
            <span className="ml-1.5 text-[13px] font-medium text-muted">{myRecipeCount}</span>
          )}
        </Link>
        <Link
          to="/dashboard/saved"
          aria-label={typeof savedCount === 'number' ? `Saved recipes, ${savedCount}` : undefined}
          aria-current={active === 'saved' ? 'page' : undefined}
          className={active === 'saved' ? activeClass : inactiveClass}
        >
          Saved recipes
          {typeof savedCount === 'number' && (
            <span className="ml-1.5 text-[13px] font-medium text-muted">{savedCount}</span>
          )}
        </Link>
        <Link
          to="/dashboard/profile"
          aria-current={active === 'profile' ? 'page' : undefined}
          className={active === 'profile' ? activeClass : inactiveClass}
        >
          Profile
        </Link>
      </nav>
    </section>
  );
}
